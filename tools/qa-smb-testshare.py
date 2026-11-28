#!/usr/bin/env python3
"""Lokaler SMB-Testserver fuer Tests der Leo-Produkte im Emulator (nur Testdaten!).

Gemeinsames Werkzeug (Hauptfassung _vorlage/module/smb-testshare/tools, gepflegt von Leo:WZ); produktneutral,
Produktname und Port setzt tools/qa-smb-testshare.ps1 (Produktblock).
Startet mit impacket einen SMB2-Server, der einen Ordner als Freigabe anbietet. Wird von
tools/qa-smb-testshare.ps1 gestartet (venv, adb reverse); Aufruf von Hand:
    python qa-smb-testshare.py --dir <Ordner> [--share QA] [--user qa] [--password qa-test-1] [--port 4445] [--comment Text]
        [--volume-serial n|0xHEX] [--throttle-kbps n] [--drop-after-bytes n [--drop-count k]]
        [--signing auto|required|off] [--user2 u --password2 p] [--lockout-after n] [--extra-share NAME:ORDNER[:ro]]
        [--deny-path MUSTER] [--disk-full-after-bytes n] [--latency-ms n] [--drop-after-seconds s] [--address a]

Hinweise: impacket meldet immer dieselbe Server-GUID ("AAAAAAAAAAAAAAAA"); fuer Tests mit einer
anderen PC-Kennung kann --guid (16 Zeichen) gesetzt werden. impacket spricht nur SMB 2.0.2 (kein SMB 3, keine
Verschluesselung): der Server entspricht immer dem Fall "nur SMB 2.x".
"""
from __future__ import annotations

import argparse
import logging
import os
import struct
import sys
import threading
import time


def redirect_output(argv: list[str]) -> None:
    """--log-file: Ausgaben selbst in <Datei> und <Datei>.err schreiben. Das Startskript darf den Serverprozess nicht mit
    umgeleiteter Ausgabe starten, sonst erbt er die Ausgabekanaele des Aufrufers und dieser kehrt nicht zurueck
    (SYNC-20261126-597). Laeuft vor den impacket-Importen, damit auch Importfehler im Protokoll stehen."""
    if "--log-file" in argv[:-1]:
        path = argv[argv.index("--log-file") + 1]
        sys.stdout = open(path, "w", encoding="utf-8", buffering=1)
        sys.stderr = open(path + ".err", "w", encoding="utf-8", buffering=1)


redirect_output(sys.argv)

from impacket import ntlm, smbserver
from impacket import smb3structs as smb2
from impacket.nt_errors import (
    STATUS_ACCOUNT_LOCKED_OUT, STATUS_DISK_FULL, STATUS_END_OF_FILE, STATUS_INVALID_HANDLE, STATUS_NO_SUCH_FILE, STATUS_OBJECT_NAME_COLLISION,
    STATUS_OBJECT_NAME_NOT_FOUND, STATUS_OBJECT_PATH_SYNTAX_BAD, STATUS_ACCESS_DENIED, STATUS_SUCCESS,
)

STATUS_SMB_BAD_TID = smbserver.STATUS_SMB_BAD_TID


def patch_windows_behaviour() -> None:
    """Gleicht vier Abweichungen von impacket gegenueber Windows aus (SYNC-20261111-165), damit Upload, Rename,
    Loeschen, Fortsetzen und Verbindungsabbruch der Ordner-Spiegelung pruefbar sind. Nur Testserver, nie produktiv.

    1. Oeffnen einer nicht vorhandenen Datei: STATUS_OBJECT_NAME_NOT_FOUND statt STATUS_NO_SUCH_FILE
       (smbj meldet sonst "Create failed", die App kann "Datei fehlt" nicht erkennen).
    2. Lesen am Dateiende: STATUS_END_OF_FILE mit Fehler-Antwort (SMB2Error) statt einer Read-Antwort
       (smbj: BufferException Underflow, der Lauf haengt im Logoff bis zum Timeout).
    3. Rename (SetInfo FileRenameInformation): Handle vor dem Umbenennen schliessen, os.replace statt os.rename,
       danach neu oeffnen (unter Windows scheitert os.rename bei offenem Handle mit WinError 32).
    4. Handles abgebrochener Verbindungen schliessen (sonst bleibt die Datei bis zum Serverneustart gesperrt),
       auch offene Pipes (sonst blockiert der RPC-Dienst srvsvc jede weitere Freigabenliste).
    """
    cmds = smbserver.SMB2Commands

    # 1. Fehlercode beim Oeffnen
    orig_create = cmds.smb2Create

    def create(connId, smbServer, recvPacket):
        resp, extra, code = orig_create(connId, smbServer, recvPacket)
        if code == STATUS_NO_SUCH_FILE:
            code = STATUS_OBJECT_NAME_NOT_FOUND
        return resp, extra, code

    cmds.smb2Create = staticmethod(create)

    # 2. Dateiende als Fehler-Antwort
    orig_read = cmds.smb2Read

    def read(connId, smbServer, recvPacket):
        resp, extra, code = orig_read(connId, smbServer, recvPacket)
        if code == STATUS_END_OF_FILE:
            return [smb2.SMB2Error()], extra, code
        return resp, extra, code

    cmds.smb2Read = staticmethod(read)

    # 3. Rename mit geschlossenem Handle
    orig_setinfo = cmds.smb2SetInfo

    def setinfo(connId, smbServer, recvPacket):
        try:
            info = smb2.SMB2SetInfo(recvPacket["Data"])
            is_rename = info["InfoType"] == smb2.SMB2_0_INFO_FILE and info["FileInfoClass"] == smb2.SMB2_FILE_RENAME_INFO
        except Exception:
            is_rename = False
        if not is_rename:
            return orig_setinfo(connId, smbServer, recvPacket)
        return rename(connId, smbServer, recvPacket, info)

    def rename(connId, smbServer, recvPacket, info):
        conn = smbServer.getConnectionData(connId)
        file_id = info["FileID"].getData()
        if file_id == b"\xff" * 16 and "SMB2_CREATE" in conn["LastRequest"]:
            file_id = conn["LastRequest"]["SMB2_CREATE"]["FileID"]
        tid = recvPacket["TreeID"]
        if tid not in conn["ConnectedShares"]:
            return [smb2.SMB2Error()], None, STATUS_SMB_BAD_TID
        share = conn["ConnectedShares"][tid]
        if file_id not in conn["OpenedFiles"]:
            return [smb2.SMB2Error()], None, STATUS_INVALID_HANDLE
        opened = conn["OpenedFiles"][file_id]
        root = share["path"]
        rinfo = smb2.FILE_RENAME_INFORMATION_TYPE_2(info["Buffer"])
        new_name = smbserver.normalize_path(rinfo["FileName"].decode("utf-16le"))
        new_path = os.path.join(root, new_name)
        if not smbserver.isInFileJail(root, new_name):
            return [smb2.SMB2Error()], None, STATUS_OBJECT_PATH_SYNTAX_BAD
        if rinfo["ReplaceIfExists"] == 0 and os.path.exists(new_path):
            return [smb2.SMB2Error()], None, STATUS_OBJECT_NAME_COLLISION
        if share["read only"] == "yes":
            return [smb2.SMB2Error()], None, STATUS_ACCESS_DENIED
        old_path = opened["FileName"]
        handle = opened["FileHandle"]
        had_handle = handle not in (smbserver.VOID_FILE_DESCRIPTOR, smbserver.PIPE_FILE_DESCRIPTOR)
        try:
            if had_handle:
                os.close(handle)
            os.replace(old_path, new_path)
            opened["FileName"] = new_path
            if had_handle:
                opened["FileHandle"] = os.open(new_path, os.O_RDWR | getattr(os, "O_BINARY", 0))
        except Exception as e:
            smbServer.log("smb2SetInfo(rename): %s" % e, logging.ERROR, connData=conn)
            # Handle moeglichst wiederherstellen, damit das spaetere Close nicht ins Leere greift
            if had_handle:
                try:
                    opened["FileHandle"] = os.open(opened["FileName"], os.O_RDWR | getattr(os, "O_BINARY", 0))
                except Exception:
                    opened["FileHandle"] = smbserver.VOID_FILE_DESCRIPTOR
            return [smb2.SMB2Error()], None, STATUS_ACCESS_DENIED
        smbServer.setConnectionData(connId, conn)
        return [smb2.SMB2SetInfo_Response()], None, STATUS_SUCCESS

    cmds.smb2SetInfo = staticmethod(setinfo)

    # 4. Handles beim Ende einer Verbindung schliessen (auch bei Abbruch)
    orig_remove = smbserver.SMBSERVER.removeConnection

    def remove_connection(self, name):
        try:
            conn = self.getConnectionData(name, checkStatus=False)
            for opened in list(conn.get("OpenedFiles", {}).values()):
                handle = opened.get("FileHandle")
                if handle not in (None, smbserver.VOID_FILE_DESCRIPTOR, smbserver.PIPE_FILE_DESCRIPTOR):
                    try:
                        os.close(handle)
                    except Exception:
                        pass
                # Offene Pipe (z. B. srvsvc) schliessen: der RPC-Dienst von impacket bedient nur eine Verbindung,
                # eine liegengebliebene Pipe blockiert sonst jede weitere Freigabenliste (LEO-20261127-024)
                if handle == smbserver.PIPE_FILE_DESCRIPTOR and opened.get("Socket") is not None:
                    try:
                        opened["Socket"].close()
                    except Exception:
                        pass
                if opened.get("DeleteOnClose") is True:
                    try:
                        os.remove(opened["FileName"])
                    except Exception:
                        pass
        except Exception:
            pass
        return orig_remove(self, name)

    smbserver.SMBSERVER.removeConnection = remove_connection


def patch_throttle_and_drop(throttle_kbps: int, drop_after_bytes: int, drop_count: int) -> None:
    """Testhilfen fuer reproduzierbare Abbrueche (SYNC-20261111-196), nur Testserver.

    --throttle-kbps n:      Lesen und Schreiben der Dateidaten auf etwa n KB/s bremsen (Pause nach jedem Datenblock),
                            damit eine Dateiaenderung waehrend des Laufs oder ein manueller Abbruch gezielt moeglich ist.
    --drop-after-bytes n:   Verbindung hart trennen (ohne Antwort, wie ein Netzabbruch), sobald auf dieser Verbindung
                            n Bytes Dateidaten uebertragen wurden (Lesen + Schreiben).
    --drop-count k:         nur die ersten k Verbindungen trennen (Standard 1), damit der Wiederholungsversuch der App durchlaeuft.
    """
    cmds = smbserver.SMB2Commands
    lock = threading.Lock()
    transferred = {}   # connId -> Bytes
    doomed = set()     # connIds, die nach der laufenden Anfrage getrennt werden
    state = {"dropped": 0}

    def account(conn_id, nbytes):
        if nbytes > 0 and throttle_kbps > 0:
            time.sleep(nbytes / (throttle_kbps * 1024.0))
        if drop_after_bytes > 0 and nbytes > 0:
            with lock:
                transferred[conn_id] = transferred.get(conn_id, 0) + nbytes
                if transferred[conn_id] >= drop_after_bytes and state["dropped"] < drop_count and conn_id not in doomed:
                    doomed.add(conn_id)
                    state["dropped"] += 1
                    print(f"[test] Verbindung {conn_id} wird nach {transferred[conn_id]} Bytes getrennt "
                          f"({state['dropped']}/{drop_count})", flush=True)

    orig_write = cmds.smb2Write
    orig_read = cmds.smb2Read

    def write(connId, smbServer, recvPacket):
        try:
            n = int(smb2.SMB2Write(recvPacket["Data"])["Length"])
        except Exception:
            n = 0
        account(connId, n)
        return orig_write(connId, smbServer, recvPacket)

    def read(connId, smbServer, recvPacket):
        resp, extra, code = orig_read(connId, smbServer, recvPacket)
        try:
            n = int(resp[0]["DataLength"]) if code == STATUS_SUCCESS else 0
        except Exception:
            n = 0
        account(connId, n)
        return resp, extra, code

    cmds.smb2Write = staticmethod(write)
    cmds.smb2Read = staticmethod(read)

    # Trennen: Ausnahme nach der Anfrage, dann beendet impacket die Verbindung ohne Antwort (Handler bricht ab)
    orig_process = smbserver.SMBSERVER.processRequest

    def process(self, connId, data):
        resp = orig_process(self, connId, data)
        if connId in doomed:
            doomed.discard(connId)
            raise ConnectionAbortedError("Testabbruch (--drop-after-bytes)")
        return resp

    smbserver.SMBSERVER.processRequest = process

def patch_volume_serial(serial: int) -> None:
    """Datentraeger-Seriennummer (FileFsVolumeInformation) setzen (SYNC-20261121-553).

    impacket meldet fuer jeden Ordner fest 0xABCDEFAA. Die App erkennt seit 0.25.7 ein anderes Laufwerk an der
    Seriennummer; mit zwei Serverstarts und verschiedenem --volume-serial laesst sich die Meldung
    "Anderes Laufwerk erkannt" ausloesen. Nur Testserver.
    """
    from impacket import smb
    smb.SMBQueryFsVolumeInfo.structure = (
        ('VolumeCreationTime', '<q'),
        ('SerialNumber', '<L=%d' % serial),
        ('VolumeLabelSize', '<L=len(VolumeLabel)'),
        ('Reserved', '<H=0x10'),
        ('VolumeLabel', ':'),
    )


def patch_negotiate(guid: bytes | None, signing: str) -> None:
    """Server-GUID (--guid) und Signierung (--signing) in der Aushandlung setzen (Development 2026-11-22).

    impacket meldet SecurityMode 1 (Signierung moeglich, nicht Pflicht) und signiert, sobald der Client es will.
      --signing auto      unveraendert (Standard)
      --signing required  SecurityMode 3: der Server verlangt Signierung
      --signing off       der Server signiert nie (Sitzung ohne Signierung); ein Client, der Signierung verlangt, scheitert
    Hinweis: impacket spricht immer nur SMB 2.0.2 (kein SMB 3, keine Verschluesselung): das ist der Fall 'nur SMB 2.x'.
    """
    cmds = smbserver.SMB2Commands
    orig_negotiate = cmds.smb2Negotiate

    def negotiate(connId, smbServer, recvPacket, isSMB1=False):
        out = orig_negotiate(connId, smbServer, recvPacket, isSMB1)
        try:
            packets = out[1]
            if packets:
                resp = packets[0]["Data"]
                if guid is not None:
                    resp["ServerGuid"] = guid
                if signing == "required":
                    resp["SecurityMode"] = 3
        except Exception as e:  # nie die Aushandlung selbst kaputt machen
            print(f"[test] Aushandlung nicht angepasst: {e}", flush=True)
        return out

    cmds.smb2Negotiate = staticmethod(negotiate)

    if signing == "off":
        orig_setup = cmds.smb2SessionSetup

        def session_setup(connId, smbServer, recvPacket):
            out = orig_setup(connId, smbServer, recvPacket)
            try:
                conn = smbServer.getConnectionData(connId, checkStatus=False)
                conn["SignatureEnabled"] = False
                smbServer.setConnectionData(connId, conn)
            except Exception as e:
                print(f"[test] Signierung nicht abgeschaltet: {e}", flush=True)
            return out

        cmds.smb2SessionSetup = staticmethod(session_setup)


def patch_lockout(limit: int) -> None:
    """--lockout-after n: nach n Fehlanmeldungen eines Kontos lehnt der Server dieses Konto mit STATUS_ACCOUNT_LOCKED_OUT ab
    (auch mit richtigem Passwort), bis der Server neu gestartet wird. Eine gelungene Anmeldung setzt den Zaehler zurueck."""
    orig = smbserver.computeNTLMv2
    fails: dict[str, int] = {}
    lock = threading.Lock()

    def compute(identity, *a, **kw):
        with lock:
            if fails.get(identity, 0) >= limit:
                print(f"[test] Konto {identity} gesperrt ({fails[identity]} Fehlanmeldungen)", flush=True)
                return STATUS_ACCOUNT_LOCKED_OUT, None
        code, key = orig(identity, *a, **kw)
        with lock:
            if code == STATUS_SUCCESS:
                fails[identity] = 0
            else:
                fails[identity] = fails.get(identity, 0) + 1
                print(f"[test] Fehlanmeldung {identity}: {fails[identity]}/{limit}", flush=True)
        return code, key

    smbserver.computeNTLMv2 = compute


def patch_fault_injection(deny: list[str], disk_full_after: int, latency_ms: int, drop_after_seconds: float, drop_count: int) -> None:
    """Fehlerinjektion (Development 2026-11-22), nur Testserver:
    --deny-path MUSTER      Oeffnen von Pfaden, die zum Muster passen (fnmatch, ohne Gross-/Kleinschreibung, Trenner '/'), ergibt
                            STATUS_ACCESS_DENIED (mehrfach angebbar, z. B. 'Gesperrt/*')
    --disk-full-after-bytes n  nach n geschriebenen Bytes (seit Serverstart) STATUS_DISK_FULL beim Schreiben
    --latency-ms n          jede Anfrage n Millisekunden verzoegern
    --drop-after-seconds s  Verbindung s Sekunden nach der ersten Anfrage hart trennen (die ersten --drop-count Verbindungen)
    """
    import fnmatch
    cmds = smbserver.SMB2Commands

    if deny:
        orig_create = cmds.smb2Create
        patterns = [d.replace("\\", "/").lower() for d in deny]

        def create(connId, smbServer, recvPacket):
            try:
                req = smb2.SMB2Create(recvPacket["Data"])
                name = smbserver.normalize_path(req["Buffer"][:req["NameLength"]].decode("utf-16le")).replace("\\", "/").lower()
                if any(fnmatch.fnmatch(name, p) for p in patterns):
                    print(f"[test] Zugriff verweigert: {name}", flush=True)
                    return [smb2.SMB2Error()], None, STATUS_ACCESS_DENIED
            except Exception:
                pass
            return orig_create(connId, smbServer, recvPacket)

        cmds.smb2Create = staticmethod(create)

    if disk_full_after > 0:
        orig_write = cmds.smb2Write
        written = {"n": 0}
        wlock = threading.Lock()

        def write(connId, smbServer, recvPacket):
            try:
                n = int(smb2.SMB2Write(recvPacket["Data"])["Length"])
            except Exception:
                n = 0
            with wlock:
                if written["n"] + n > disk_full_after:
                    print(f"[test] Datentraeger voll nach {written['n']} Bytes", flush=True)
                    return [smb2.SMB2Error()], None, STATUS_DISK_FULL
                written["n"] += n
            return orig_write(connId, smbServer, recvPacket)

        cmds.smb2Write = staticmethod(write)

    if latency_ms > 0 or drop_after_seconds > 0:
        orig_process = smbserver.SMBSERVER.processRequest
        started: dict = {}
        dropped = {"n": 0}
        plock = threading.Lock()

        def process(self, connId, data):
            if latency_ms > 0:
                time.sleep(latency_ms / 1000.0)
            if drop_after_seconds > 0:
                with plock:
                    t0 = started.setdefault(connId, time.monotonic())
                    if time.monotonic() - t0 >= drop_after_seconds and dropped["n"] < drop_count:
                        dropped["n"] += 1
                        started.pop(connId, None)
                        print(f"[test] Verbindung {connId} nach {drop_after_seconds} s getrennt ({dropped['n']}/{drop_count})", flush=True)
                        raise ConnectionAbortedError("Testabbruch (--drop-after-seconds)")
            return orig_process(self, connId, data)

        smbserver.SMBSERVER.processRequest = process


# Rechte, die eine Nur-lesen-Freigabe schon beim Oeffnen abweist: FILE_WRITE_DATA/ADD_FILE, FILE_APPEND_DATA/ADD_SUBDIRECTORY,
# FILE_WRITE_EA, FILE_WRITE_ATTRIBUTES, DELETE, GENERIC_WRITE, GENERIC_ALL. MAXIMUM_ALLOWED bleibt erlaubt.
READ_ONLY_DENIED_ACCESS = 0x2 | 0x4 | 0x10 | 0x100 | 0x10000 | 0x40000000 | 0x10000000


def patch_read_only_shares() -> None:
    """Nur-lesen-Freigaben wie Windows (SYNC-20261127-658):
    - Schon das OEFFNEN mit Schreibrecht oder mit einer anderen Absicht als FILE_OPEN ergibt STATUS_ACCESS_DENIED. impacket
      lehnt sonst erst das Schreiben ab, so ist die Schreibrechtspruefung der App nicht testbar.
    - impacket oeffnet Dateien dieser Freigaben unter Windows ohne O_BINARY; das Lesen endet dann am ersten Byte 0x1A.
    - IPC$ (Pipes, z. B. srvsvc fuer die Liste der Freigaben) bleibt ausgenommen; FILE_OPEN_IF auf eine vorhandene
      Pipe gilt wie unter Windows als FILE_OPEN (Client der App, smbj-rpc).
    """
    cmds = smbserver.SMB2Commands
    orig_create = cmds.smb2Create

    def pipe_open(smbServer, recvPacket):
        # smbj-rpc (NamedPipe der App) oeffnet Pipes mit FILE_OPEN_IF und MAXIMUM_ALLOWED; impacket macht daraus
        # O_CREAT und weist das auf IPC$ (read only) ohne Protokoll ab. Windows oeffnet die vorhandene Pipe:
        # CreateDisposition fuer registrierte Pipes auf FILE_OPEN setzen (Offset 36 im SMB2-CREATE, LEO-20261127-024).
        try:
            data = recvPacket["Data"]
            req = smb2.SMB2Create(data)
            name = smbserver.normalize_path(req["Buffer"][:req["NameLength"]].decode("utf-16le"))
            if int(req["CreateDisposition"]) != smb2.FILE_OPEN and name in smbServer.getRegisteredNamedPipes():
                raw = bytearray(data)
                struct.pack_into("<I", raw, 36, smb2.FILE_OPEN)
                recvPacket["Data"] = bytes(raw)
                print(f"[test] Pipe '{name}': CreateDisposition {int(req['CreateDisposition'])} -> FILE_OPEN", flush=True)
        except Exception as e:
            print(f"[test] Pipe-Oeffnen nicht angepasst: {e}", flush=True)
        return recvPacket

    def create(connId, smbServer, recvPacket):
        share = None
        try:
            share = smbServer.getConnectionData(connId)["ConnectedShares"].get(recvPacket["TreeID"])
        except Exception as e:
            print(f"[test] Freigabe nicht bestimmbar: {e}", flush=True)
        # IPC$ (share type 3) ist bei impacket auch "read only", dort laufen aber die Pipes (srvsvc fuer die
        # Freigabenliste, LEO-20261127-023): nie abweisen.
        if share is not None and str(share.get("share type", "0")).strip() == "3":
            return orig_create(connId, smbServer, pipe_open(smbServer, recvPacket))
        if share is None or str(share.get("read only", "no")).lower() != "yes":
            return orig_create(connId, smbServer, recvPacket)
        req = smb2.SMB2Create(recvPacket["Data"])
        if int(req["DesiredAccess"]) & READ_ONLY_DENIED_ACCESS or int(req["CreateDisposition"]) != smb2.FILE_OPEN:
            name = req["Buffer"][:req["NameLength"]].decode("utf-16le")
            print(f"[test] nur lesen, abgewiesen: '{name}' access=0x{int(req['DesiredAccess']):x}", flush=True)
            return [smb2.SMB2Error()], None, STATUS_ACCESS_DENIED
        before = set(smbServer.getConnectionData(connId)["OpenedFiles"])
        out = orig_create(connId, smbServer, recvPacket)
        if sys.platform == "win32":
            import msvcrt
            opened = smbServer.getConnectionData(connId)["OpenedFiles"]
            for file_id in set(opened) - before:
                handle = opened[file_id].get("FileHandle")
                if isinstance(handle, int) and handle > 0 and handle not in (
                        smbserver.VOID_FILE_DESCRIPTOR, smbserver.PIPE_FILE_DESCRIPTOR):
                    msvcrt.setmode(handle, os.O_BINARY)
        return out

    cmds.smb2Create = staticmethod(create)


def patch_exclusive_port() -> None:
    """Ein belegter Port weist den zweiten Start ab (SYNC-20261127-658). impacket setzt die Wiederverwendung der Adresse;
    unter Windows lauschen dann zwei Server auf demselben Port, und Tests treffen unbemerkt den falschen."""
    orig_bind = smbserver.SMBSERVER.server_bind

    def server_bind(self):
        if sys.platform == "win32":
            import socket
            self.allow_reuse_address = False
            self.socket.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        return orig_bind(self)

    smbserver.SMBSERVER.server_bind = server_bind


def port_in_use(address: str, port: int) -> bool:
    """Nimmt schon jemand Verbindungen an? Erfasst auch einen Server, der auf allen Adressen lauscht."""
    import socket
    target = "127.0.0.1" if address in ("0.0.0.0", "") else address
    try:
        with socket.create_connection((target, port), timeout=1):
            return True
    except OSError:
        return False


def parse_serial(text: str) -> int:
    """Seriennummer als Dezimal- oder 0x-Hexzahl, 32 Bit, nicht 0 (0 gilt in der App als 'keine Angabe')."""
    value = int(text, 0)
    if not 0 < value <= 0xFFFFFFFF:
        raise argparse.ArgumentTypeError("--volume-serial muss zwischen 1 und 0xFFFFFFFF liegen")
    return value


def main() -> int:
    ap = argparse.ArgumentParser(description="SMB-Testfreigabe fuer Tests der Leo-Produkte (nur Testdaten)")
    ap.add_argument("--comment", default="Leo-Test", help="Kommentar der Freigaben (Standard Leo-Test; die .ps1 setzt '<Produkt>-Test')")
    ap.add_argument("--dir", required=True, help="Ordner, der als Freigabe bereitgestellt wird")
    ap.add_argument("--share", default="QA", help="Freigabename (Standard QA)")
    ap.add_argument("--user", default="qa", help="Benutzer (Standard qa)")
    ap.add_argument("--password", default="qa-test-1", help="Testpasswort (nur Testdaten)")
    ap.add_argument("--port", type=int, default=4445, help="lokaler Port (Standard 4445; Windows belegt 445)")
    ap.add_argument("--address", default="127.0.0.1", help="Bindeadresse (Standard nur localhost)")
    ap.add_argument("--guid", default="", help="optional: 16 Zeichen Server-GUID statt AAAA...")
    ap.add_argument("--volume-serial", type=parse_serial, default=0xABCDEFAA,
                    help="Datentraeger-Seriennummer (dezimal oder 0x..., Standard 0xABCDEFAA)")
    ap.add_argument("--throttle-kbps", type=int, default=0, help="Datenrate in KB/s begrenzen (0 = unbegrenzt)")
    ap.add_argument("--drop-after-bytes", type=int, default=0, help="Verbindung nach n uebertragenen Bytes trennen (0 = aus)")
    ap.add_argument("--drop-count", type=int, default=1, help="nur die ersten k Verbindungen trennen (Standard 1)")
    ap.add_argument("--signing", choices=("auto", "required", "off"), default="auto",
                    help="Signierung: auto = impacket-Standard (moeglich, nicht Pflicht), required = Server verlangt sie, off = nie")
    ap.add_argument("--user2", default="", help="zweiter Benutzer (optional, zusammen mit --password2)")
    ap.add_argument("--password2", default="", help="Passwort des zweiten Benutzers")
    ap.add_argument("--lockout-after", type=int, default=0, help="Konto nach n Fehlanmeldungen sperren (0 = aus)")
    ap.add_argument("--extra-share", action="append", default=[], metavar="NAME:ORDNER[:ro]",
                    help="weitere Freigabe, optional schreibgeschuetzt (:ro); mehrfach angebbar")
    ap.add_argument("--deny-path", action="append", default=[], metavar="MUSTER",
                    help="Oeffnen passender Pfade ergibt Zugriff verweigert (fnmatch, z. B. 'Gesperrt/*'); mehrfach angebbar")
    ap.add_argument("--disk-full-after-bytes", type=int, default=0, help="nach n geschriebenen Bytes 'Datentraeger voll' (0 = aus)")
    ap.add_argument("--latency-ms", type=int, default=0, help="jede Anfrage um n Millisekunden verzoegern (0 = aus)")
    ap.add_argument("--drop-after-seconds", type=float, default=0, help="Verbindung n Sekunden nach der ersten Anfrage trennen (0 = aus)")
    ap.add_argument("--log-file", default="", help="Ausgaben in diese Datei und <Datei>.err schreiben (statt Umleitung durch den Aufrufer)")
    args = ap.parse_args()

    os.makedirs(args.dir, exist_ok=True)
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(message)s")

    guid = None
    if args.guid:
        if len(args.guid) != 16:
            print("--guid braucht genau 16 Zeichen", file=sys.stderr)
            return 2
        guid = args.guid.encode("ascii")  # impacket setzt die GUID fest im Modul: zur Laufzeit ersetzen
    if bool(args.user2) != bool(args.password2):
        print("--user2 und --password2 gehoeren zusammen", file=sys.stderr)
        return 2
    extra = []
    for spec in args.extra_share:
        parts = spec.split(":")
        # Laufwerksbuchstabe im Pfad ("QA2:C:\\x:ro"): Name = erster Teil, Rest ist Ordner, optional ":ro" am Ende
        name, rest = parts[0], parts[1:]
        read_only = bool(rest) and rest[-1].lower() == "ro"
        folder = ":".join(rest[:-1] if read_only else rest)
        if not name or not folder:
            print(f"--extra-share '{spec}' ungueltig (NAME:ORDNER[:ro])", file=sys.stderr)
            return 2
        os.makedirs(folder, exist_ok=True)
        extra.append((name.upper(), os.path.abspath(folder), read_only))

    patch_windows_behaviour()
    patch_negotiate(guid, args.signing)
    if args.volume_serial != 0xABCDEFAA:
        patch_volume_serial(args.volume_serial)
    if args.throttle_kbps > 0 or args.drop_after_bytes > 0:
        patch_throttle_and_drop(args.throttle_kbps, args.drop_after_bytes, args.drop_count)
    if args.lockout_after > 0:
        patch_lockout(args.lockout_after)
    if args.deny_path or args.disk_full_after_bytes > 0 or args.latency_ms > 0 or args.drop_after_seconds > 0:
        patch_fault_injection(args.deny_path, args.disk_full_after_bytes, args.latency_ms, args.drop_after_seconds, args.drop_count)
    patch_read_only_shares()
    patch_exclusive_port()
    busy = f"Port {args.port} auf {args.address} ist schon belegt (anderer Testserver?): nicht gestartet"
    if port_in_use(args.address, args.port):
        print(busy, file=sys.stderr, flush=True)
        return 3
    try:
        server = smbserver.SimpleSMBServer(listenAddress=args.address, listenPort=args.port)
    except OSError as e:
        print(f"{busy} ({e})", file=sys.stderr, flush=True)
        return 3
    server.addShare(args.share.upper(), os.path.abspath(args.dir), args.comment)
    for name, folder, read_only in extra:
        server.addShare(name, folder, args.comment, readOnly="yes" if read_only else "no")
    server.setSMB2Support(True)
    server.addCredential(args.user, 1000, "aad3b435b51404eeaad3b435b51404ee", ntlm.compute_nthash(args.password).hex())
    if args.user2:
        server.addCredential(args.user2, 1001, "aad3b435b51404eeaad3b435b51404ee", ntlm.compute_nthash(args.password2).hex())
    server.setLogFile("")
    print(f"SMB-Testserver auf {args.address}:{args.port}, Freigabe {args.share.upper()} -> {os.path.abspath(args.dir)}, Benutzer {args.user}"
          f", Signierung {args.signing}", flush=True)
    for name, folder, read_only in extra:
        print(f"  weitere Freigabe {name} -> {folder}{' (nur lesen)' if read_only else ''}", flush=True)
    server.start()
    return 0


if __name__ == "__main__":
    sys.exit(main())
