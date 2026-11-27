package com.sync2pc.app.backup

import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.data.FolderMapping
import com.sync2pc.app.data.MirrorState
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.ProfileType
import com.sync2pc.app.data.SmbEncryption
import com.sync2pc.app.data.SyncedFile
import com.sync2pc.app.sync.PcCheckMode
import com.sync2pc.app.sync.PcIdentity
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Inhalt einer Sicherung. Passwörter im Klartext (nur im Speicher), Schlüssel = Profil-ID aus der Sicherung. */
data class BackupContent(
    val appVersion: String,
    val createdAt: Long,
    /** Globale Einstellungen: Werte vom Typ Boolean, Int oder String */
    val settings: Map<String, Any>,
    val profiles: List<Profile>,
    val passwords: Map<Long, String>,
    val mappings: List<FolderMapping>,
    val synced: List<SyncedFile>,
    val mirrorStates: List<MirrorState>,
    /** Profile der Sicherung mit unbekannter Ordnerstruktur (Name): werden nicht importiert, nie still auf V1 gesetzt */
    val rejectedProfiles: List<String> = emptyList(),
)

/**
 * Ergebnis des Einlesens. [passwordOk]: null = Datei ohne Passwörter, false = Export-Passwort fehlt/falsch.
 * [verified]: «bestätigt» (SYNC-20261120-515) = Format 2 UND Schlüssel aus dem richtigen Export-Passwort UND Prüfsumme geprüft.
 * Nur dann ist der Inhalt (Ziele, PC-Kennungen) als unverändert belegt. Nicht aus [passwordOk] ableiten: Format 1 mit richtigem
 * Passwort hat passwordOk = true, ist aber nicht bestätigt (keine Prüfsumme).
 */
data class ParsedBackup(val content: BackupContent, val encrypted: Boolean, val passwordOk: Boolean?, val verified: Boolean = false,
    /** Formatversion der Datei (1 = altes Format ohne Prüfsumme) */
    val formatVersion: Int = BackupCodec.VERSION,
)

open class BackupException(message: String) : Exception(message)

/** Import gerade nicht möglich (eine Synchronisierung läuft): kein Fehler der Datei, Toast «Import nicht möglich» (SYNC-20261120-528) */
class BackupBusyException(message: String) : BackupException(message)

/**
 * Dateiformat der Sicherung (JSON). Reine Kotlin/Java-Logik, damit sie per Unit-Test prüfbar ist.
 *
 * SMB-Passwörter stehen nur in der Datei, wenn ein Export-Passwort gesetzt ist. Dann sind sie mit
 * AES-256-GCM verschlüsselt; der Schlüssel entsteht per PBKDF2-HMAC-SHA256 aus dem Export-Passwort.
 * Ein verschlüsselter Prüfwert erkennt ein falsches Export-Passwort.
 */
object BackupCodec {
    const val FORMAT = "leosync-backup"
    /** Erhöhen, wenn sich das Format inkompatibel ändert; ältere Versionen müssen lesbar bleiben */
    const val VERSION = 2
    const val DEFAULT_ITERATIONS = 210_000
    /** Obergrenze für «iterations» aus einer Datei (SYNC-20261120-506; von 5 Mio. auf 1 Mio. gesenkt, SYNC-20261120-515) */
    const val MAX_ITERATIONS = 1_000_000
    /** Endung der Sicherungsdatei (SYNC-20261122-559; früher ".json", der Import liest beide, erkannt wird am Inhalt) */
    const val FILE_EXTENSION = ".leo"

    /** Vorgeschlagener Dateiname: «[prefix]_[Datum]» + [FILE_EXTENSION] (Datum als yyyy-MM-dd, vom Aufrufer) */
    fun fileName(prefix: String, date: String): String = prefix + "_" + date + FILE_EXTENSION
    private const val MAC_KEY_LABEL = "leosync-backup-mac-v2"
    private const val CHECK_PLAIN = "LeoSync"
    private const val GCM_IV = 12

    // ---- Schreiben ---------------------------------------------------------------------
    fun encode(
        c: BackupContent,
        exportPassword: String?,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        val aad = aadFor(VERSION)

        if (exportPassword.isNullOrEmpty()) {
            // Ohne Export-Passwort: flache Datei ohne Passwörter und ohne Prüfsumme (keine Prüfung möglich)
            fillBody(root, c, null, random, aad)
            return root.toString()
        }
        // Mit Export-Passwort: Inhalt als eine Zeichenkette «payload», darüber «mac» (HMAC-SHA256 über genau diese Zeichen)
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val key = deriveKey(exportPassword, salt, iterations)
        root.put("crypto", JSONObject().apply {
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iterations", iterations)
            put("salt", b64(salt))
            put("check", encrypt(key, CHECK_PLAIN, random, aad))
        })
        val body = JSONObject()
        fillBody(body, c, key, random, aad)
        val payload = body.toString()
        root.put("payload", payload)
        root.put("mac", b64(mac(key, VERSION, payload)))
        return root.toString()
    }

    private fun fillBody(root: JSONObject, c: BackupContent, key: SecretKey?, random: SecureRandom, aad: ByteArray?) {
        root.put("app", c.appVersion)
        root.put("created", c.createdAt)
        root.put("settings", JSONObject().apply { c.settings.forEach { (k, v) -> put(k, v) } })
        root.put("profiles", JSONArray().apply {
            for (p in c.profiles) {
                val o = profileToJson(p)
                val pw = c.passwords[p.id]
                if (key != null && !pw.isNullOrEmpty()) o.put("password", encrypt(key, pw, random, aad))
                put(o)
            }
        })
        root.put("folderMappings", JSONArray().apply {
            for (m in c.mappings) put(JSONObject().apply {
                put("profileId", m.profileId); put("groupKey", m.groupKey)
                put("folderName", m.folderName); put("seen", m.seen)
            })
        })
        root.put("syncedFiles", JSONArray().apply {
            for (s in c.synced) put(JSONObject().apply {
                put("profileId", s.profileId); put("sourceKey", s.sourceKey); put("mediaUri", s.mediaUri)
                put("size", s.size); put("dateModified", s.dateModified)
                if (s.partialHash != null) put("partialHash", s.partialHash)
                put("remotePath", s.remotePath); put("syncedAt", s.syncedAt); put("verified", s.verified)
                // Lösch-Zustand wird bewusst nicht gesichert (gilt nur für das Gerät, auf dem gelöscht wurde)
            })
        })
        root.put("mirrorState", JSONArray().apply {
            for (s in c.mirrorStates) put(JSONObject().apply {
                put("profileId", s.profileId); put("relPath", s.relPath)
                put("localSize", s.localSize); put("localModified", s.localModified)
                put("remoteSize", s.remoteSize); put("remoteModified", s.remoteModified); put("syncedAt", s.syncedAt)
            })
        })
    }

    // ---- Lesen -------------------------------------------------------------------------
    /** Kurzer Blick in die Datei (für die Vorschau), ohne Passwörter zu entschlüsseln */
    fun isEncrypted(json: String): Boolean = root(json).has("crypto")

    fun parse(json: String, exportPassword: String?): ParsedBackup {
        val outer = root(json)
        val version = outer.optInt("version", 0)
        if (version < 1 || version > VERSION)
            throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_version, version, VERSION))
        val aad = aadFor(version)

        var key: SecretKey? = null
        var passwordOk: Boolean? = null
        val crypto = outer.optJSONObject("crypto")
        if (crypto != null) {
            passwordOk = false
            // Fehlende oder ungültige Felder einer präparierten Datei als BackupException (verständliche Meldung, Review 506)
            val iterations = try { crypto.getInt("iterations") } catch (e: Exception) {
                throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_iterations))
            }
            // Obergrenze gegen präparierte Dateien (Rechenzeit); technische Untergrenze 1, sonst keine
            if (iterations < 1 || iterations > MAX_ITERATIONS)
                throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_iterations))
            if (!exportPassword.isNullOrEmpty()) {
                val k = try { deriveKey(exportPassword, unb64(crypto.getString("salt")), iterations) } catch (e: Exception) {
                    throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_json))
                }
                val check = try { crypto.getString("check") } catch (e: Exception) {
                    throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_json))
                }
                if (decryptOrNull(k, check, aad) == CHECK_PLAIN) { key = k; passwordOk = true }
            }
        }

        // Ab Format 2 steht der Inhalt einer geschützten Datei als Zeichenkette «payload» daneben «mac».
        // Mit richtigem Export-Passwort wird die Prüfsumme VOR jeder weiteren Auswertung geprüft (zeitkonstanter Vergleich).
        var macChecked = false
        val root: JSONObject = if (version >= 2 && crypto != null && outer.has("payload")) {
            val payload = outer.optString("payload", "")
            if (key != null) {
                val given = try { unb64(outer.optString("mac", "")) } catch (e: Exception) { ByteArray(0) }
                if (!outer.has("mac") || !MessageDigest.isEqual(mac(key, version, payload), given)) throw tampered()
                macChecked = true
            }
            try { JSONObject(payload) } catch (e: Exception) {
                if (key != null) throw tampered() else throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_json))
            }
        } else {
            // Format 2 mit Export-Passwort ohne Inhalt/Prüfsumme (z. B. entfernt): nicht als unverändert behandeln
            if (version >= 2 && crypto != null && key != null) throw tampered()
            outer
        }

        val settings = LinkedHashMap<String, Any>()
        root.optJSONObject("settings")?.let { s -> s.keys().forEach { k -> settings[k] = s.get(k) } }

        val profiles = ArrayList<Profile>()
        val rejected = ArrayList<String>()
        val passwords = HashMap<Long, String>()
        root.optJSONArray("profiles")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                // Ordnerstruktur: fehlt das Feld (alte Sicherung) = V1; unbekannter Code = Profil nicht importieren
                if (o.has("folderLayout") && FolderLayout.parse(o.optString("folderLayout")) == null) {
                    rejected += o.optString("name", "?").trim() + " (" + o.optString("folderLayout") + ")"
                    continue
                }
                val p = profileFromJson(o)
                profiles += p
                if (key != null && o.has("password")) decryptOrNull(key, o.getString("password"), aad)?.let { passwords[p.id] = it }
            }
        }
        val mappings = objects(root.optJSONArray("folderMappings")).map {
            FolderMapping(it.getLong("profileId"), it.getString("groupKey"), it.getString("folderName"), it.optBoolean("seen", false))
        }.mapNotNull { m ->
            // Pfad bereinigen (kein ".." usw.); ungültige Zuordnungen verwerfen
            val safe = com.sync2pc.app.sync.FolderNames.sanitizePath(m.folderName)
            if (safe.isEmpty() || safe.split('\\').size > 2) null else m.copy(folderName = safe)
        }
        val synced = objects(root.optJSONArray("syncedFiles")).map {
            SyncedFile(
                profileId = it.getLong("profileId"), sourceKey = it.getString("sourceKey"),
                mediaUri = it.optString("mediaUri", ""), size = it.getLong("size"),
                dateModified = it.getLong("dateModified"),
                partialHash = if (it.has("partialHash")) it.getString("partialHash") else null,
                remotePath = it.optString("remotePath", ""), syncedAt = it.optLong("syncedAt", 0),
                verified = it.optBoolean("verified", false),
            )
        }
        val mirror = objects(root.optJSONArray("mirrorState")).map {
            MirrorState(
                it.getLong("profileId"), it.getString("relPath"), it.getLong("localSize"), it.getLong("localModified"),
                it.getLong("remoteSize"), it.getLong("remoteModified"), it.optLong("syncedAt", 0),
            )
        }
        val content = BackupContent(
            appVersion = root.optString("app", "?"), createdAt = root.optLong("created", 0),
            settings = settings, profiles = profiles, passwords = passwords,
            mappings = mappings, synced = synced, mirrorStates = mirror, rejectedProfiles = rejected,
        )
        return ParsedBackup(content, encrypted = crypto != null, passwordOk = passwordOk, verified = verifiedFile(version, key != null, macChecked), formatVersion = version)
    }

    /** Reine Regel zu [ParsedBackup.verified]: nur Format >= 2 mit Schlüssel UND geprüfter Prüfsumme */
    internal fun verifiedFile(version: Int, hasKey: Boolean, macChecked: Boolean): Boolean = version >= 2 && hasKey && macChecked

    private fun root(json: String): JSONObject {
        val r = try { JSONObject(json) } catch (e: Exception) { throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_json)) }
        if (r.optString("format") != FORMAT) throw BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_format))
        return r
    }

    private fun objects(arr: JSONArray?): List<JSONObject> =
        if (arr == null) emptyList() else (0 until arr.length()).map { arr.getJSONObject(it) }

    // ---- Profile ----------------------------------------------------------------------
    // Fehlende Felder (ältere Sicherungen) bekommen die Standardwerte der App.
    private fun profileToJson(p: Profile) = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("enabled", p.enabled)
        put("smbPath", p.smbPath); put("smbUser", p.smbUser); put("smbDomain", p.smbDomain)
        put("sourceFolders", p.sourceFolders)
        put("includeImages", p.includeImages); put("includeVideos", p.includeVideos)
        put("includeSubfolders", p.includeSubfolders); put("deleteMode", p.deleteMode); put("verifyUpload", p.verifyUpload)
        put("profileType", p.profileType); put("direction", p.direction); put("localTreeUri", p.localTreeUri)
        put("remoteSubfolder", p.remoteSubfolder); put("propagateDeletes", p.propagateDeletes)
        put("conflictMode", p.conflictMode); put("includePatterns", p.includePatterns)
        put("excludePatterns", p.excludePatterns); put("remotePollMinutes", p.remotePollMinutes)
        put("trashRetentionDays", p.trashRetentionDays)
        put("massDeletePercent", p.massDeletePercent)
        put("keepVersions", p.keepVersions)
        put("verifyLevel", p.verifyLevel)
        put("pcCheck", p.pcCheck); put("pcGuid", p.pcGuid); put("pcGuidHost", p.pcGuidHost)
        put("pcName", p.pcName); put("pcDnsName", p.pcDnsName)
        put("folderLayout", p.layout().code)
        put("smbEncryption", p.encryption().name)
        put("splitByType", p.splitByType); put("splitBySource", p.splitBySource)
    }

    /** Prüfstufe (0.9.0); ältere Sicherungen kennen nur verifyUpload: an = "Wenig" (wie bisher), aus = "Aus" */
    private fun verifyLevelFromJson(o: JSONObject, d: Profile): Int = when {
        o.has("verifyLevel") -> o.optInt("verifyLevel", d.verifyLevel).coerceIn(0, 4)
        o.has("verifyUpload") -> if (o.optBoolean("verifyUpload", true)) 1 else 0
        else -> d.verifyLevel
    }

    /**
     * Fotos und Videos aus der Sicherung; ein Fotos-Profil mit beiden aus (sicherte nichts, SYNC-20261115-384) wird auf «beide an»
     * gesetzt, statt das Profil zu verwerfen.
     */
    internal fun normalizedMedia(o: JSONObject, d: Profile): Pair<Boolean, Boolean> {
        val img = o.optBoolean("includeImages", d.includeImages)
        val vid = o.optBoolean("includeVideos", d.includeVideos)
        return mediaFlags(img, vid, ProfileType.of(o.optString("profileType", d.profileType)) == ProfileType.PHOTOS)
    }

    /** Reine Regel zu [normalizedMedia] */
    internal fun mediaFlags(images: Boolean, videos: Boolean, photosProfile: Boolean): Pair<Boolean, Boolean> =
        if (photosProfile && !images && !videos) true to true else images to videos

    private fun profileFromJson(o: JSONObject): Profile {
        val d = Profile()
        return Profile(
            id = o.optLong("id", 0), name = o.optString("name", d.name).trim(), enabled = o.optBoolean("enabled", d.enabled),
            smbPath = o.optString("smbPath", d.smbPath), smbUser = o.optString("smbUser", d.smbUser),
            smbDomain = o.optString("smbDomain", d.smbDomain), smbPasswordEnc = "",
            sourceFolders = o.optString("sourceFolders", d.sourceFolders), wifiSsids = "", // WLAN-Namen aus Sicherungen werden ignoriert (0.19.0, SYNC-20261115-351)
            includeImages = normalizedMedia(o, d).first, includeVideos = normalizedMedia(o, d).second,
            includeSubfolders = o.optBoolean("includeSubfolders", d.includeSubfolders),
            deleteMode = o.optString("deleteMode", d.deleteMode), verifyUpload = o.optBoolean("verifyUpload", d.verifyUpload),
            profileType = o.optString("profileType", d.profileType), direction = o.optString("direction", d.direction),
            localTreeUri = o.optString("localTreeUri", d.localTreeUri), remoteSubfolder = o.optString("remoteSubfolder", d.remoteSubfolder),
            propagateDeletes = o.optBoolean("propagateDeletes", d.propagateDeletes),
            conflictMode = o.optString("conflictMode", d.conflictMode),
            includePatterns = o.optString("includePatterns", d.includePatterns),
            excludePatterns = o.optString("excludePatterns", d.excludePatterns),
            remotePollMinutes = o.optInt("remotePollMinutes", d.remotePollMinutes),
            trashRetentionDays = o.optInt("trashRetentionDays", d.trashRetentionDays),
            massDeletePercent = o.optInt("massDeletePercent", d.massDeletePercent).coerceIn(1, 100),
            keepVersions = o.optBoolean("keepVersions", d.keepVersions),
            verifyLevel = verifyLevelFromJson(o, d),
            // PC-Erkennung: seit 0.19.0 immer GUID (WIFI/BOTH aus alten Sicherungen werden als GUID gespeichert; ohne bekannte Kennung
            // wartet das Profil auf «Verbindung testen»); Kennung/Host normalisiert (Kleinbuchstaben)
            pcCheck = PcCheckMode.parse(o.optString("pcCheck", "")).name,
            pcGuid = PcIdentity.normalize(o.optString("pcGuid", "")).orEmpty(),
            pcGuidHost = PcIdentity.normalizeHost(o.optString("pcGuidHost", "")),
            // Rechnernamen zur Kennung (SYNC-20261126-627): fehlend = leer (ältere Sicherungen)
            pcName = if (o.isNull("pcName")) "" else o.optString("pcName", "").trim(),
            pcDnsName = if (o.isNull("pcDnsName")) "" else o.optString("pcDnsName", "").trim(),
            // Ordnerstruktur (SYNC-20261109-083): fehlend = V1; unbekannte Codes wurden in parse() schon aussortiert
            folderLayout = FolderLayout.parse(if (o.has("folderLayout")) o.optString("folderLayout") else null)?.code ?: FolderLayout.MONTH_SUFFIX.code,
            // SMB3-Verschlüsselung (SYNC-20261111-144): fehlend/leer = PREFERRED, vorhanden aber unbekannt = REQUIRED (-172)
            smbEncryption = SmbEncryption.parse(if (o.isNull("smbEncryption")) "" else o.optString("smbEncryption", "")).name,
            // Zusatzebenen (SYNC-20261125-583): fehlend = aus (alte Sicherungen)
            splitByType = o.optBoolean("splitByType", false),
            splitBySource = o.optBoolean("splitBySource", false),
        )
    }

    // ---- Kryptografie --------------------------------------------------------------------
    fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    /** "IV:Chiffrat" (beides Base64) */
    fun encrypt(key: SecretKey, plain: String, random: SecureRandom = SecureRandom(), aad: ByteArray? = null): String {
        val iv = ByteArray(GCM_IV).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        if (aad != null) cipher.updateAAD(aad)
        return b64(iv) + ":" + b64(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    fun decryptOrNull(key: SecretKey, value: String, aad: ByteArray? = null): String? = try {
        val (iv, ct) = value.split(':', limit = 2).let { unb64(it[0]) to unb64(it[1]) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        if (aad != null) cipher.updateAAD(aad)
        String(cipher.doFinal(ct), Charsets.UTF_8)
    } catch (e: Exception) { null }

    /** Gebundene Daten (AES-GCM) ab Format 2: Formatkennung und Version; Format 1 hat keine (null) */
    private fun aadFor(version: Int): ByteArray? =
        if (version >= 2) "$FORMAT/$version".toByteArray(Charsets.UTF_8) else null

    /**
     * Prüfsumme ab Format 2: HMAC-SHA256 mit einem vom Verschlüsselungsschlüssel getrennt abgeleiteten Schlüssel
     * (HMAC(Verschlüsselungsschlüssel, Kennzeichen)) über Formatkennung, Version und die gespeicherte Zeichenkette «payload».
     */
    private fun mac(encKey: SecretKey, version: Int, payload: String): ByteArray {
        fun hmac(k: ByteArray, data: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(k, "HmacSHA256")) }.doFinal(data)
        val macKey = hmac(encKey.encoded, MAC_KEY_LABEL.toByteArray(Charsets.UTF_8))
        return hmac(macKey, "$FORMAT/$version\n$payload".toByteArray(Charsets.UTF_8))
    }

    private fun tampered() = BackupException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.backup_err_tampered))

    private fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)
}

/**
 * Regeln für das Vertrauen in einen PC beim Import (SYNC-20261120-515). Reine Logik ohne Android, als JVM-Test prüfbar.
 * Nur eine bestätigte Datei ([ParsedBackup.verified]) bringt PC-Kennungen mit; sonst startet jedes Profil im Zustand
 * «PC noch nicht erkannt» (DEC-289): gelernt wird nur im Profil-Editor («Verbindung testen» oder Speichern).
 */
object ImportTrust {

    /** Profil für die Datenbank: nicht bestätigt = pcGuid, pcGuidHost und Rechnernamen leer (pcCheck bleibt, alle übrigen Felder unverändert) */
    fun applyPcTrust(p: Profile, verified: Boolean): Profile =
        if (verified) p else p.copy(pcGuid = "", pcGuidHost = "", pcName = "", pcDnsName = "")

    /** Ziel «\\PC\Freigabe» aus smbPath; leer, wenn kein PC angegeben ist */
    fun target(p: Profile): String {
        val t = com.sync2pc.app.smb.SmbTarget.parse(p.smbPath)
        if (t != null) return "\\\\" + t.host + "\\" + t.share
        val host = com.sync2pc.app.smb.SmbTarget.hostOf(p.smbPath) ?: return ""
        return "\\\\$host"
    }

    /** Benutzer mit Domäne («DOMÄNE\benutzer»); leer, wenn kein Benutzer gesetzt ist */
    fun user(p: Profile): String {
        val u = p.smbUser.trim()
        if (u.isEmpty()) return ""
        val d = p.smbDomain.trim()
        return if (d.isEmpty()) u else "$d\\$u"
    }

    /** Ist der PC des Profils (nach [applyPcTrust]) bekannt, d. h. gilt eine gespeicherte Kennung für den Host des Pfads? */
    fun pcKnown(p: Profile): Boolean {
        val host = com.sync2pc.app.smb.SmbTarget.hostOf(p.smbPath) ?: return false
        return PcIdentity.storedFor(p.pcGuid, p.pcGuidHost, host) != null
    }

    /** Hat das Profil ein Ziel, dessen PC im Profil bestätigt werden muss? (Ziel vorhanden, PC nicht bekannt) */
    fun needsPcConfirm(p: Profile): Boolean = target(p).isNotEmpty() && !pcKnown(p)

    /** Soll für das Profil «Passwort neu eingeben» gemeldet werden? Nur bei bekanntem PC (sonst steht es unter «PC bestätigen»). */
    fun needsPasswordOnly(p: Profile, passwordMissing: Boolean): Boolean = passwordMissing && p.smbUser.isNotBlank() && pcKnown(p)
}