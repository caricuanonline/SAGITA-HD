package com.example.auth

import com.example.domain.model.FloorCode
import com.example.domain.model.TeamCode
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import java.security.MessageDigest

/**
 * Definition of an isolated UAT test account for validating all 7 SAGITA V3.1
 * role dashboards without requiring 7 separate Google accounts or touching
 * production Cloud Firestore unauthenticated.
 */
data class UatTestAccount(
    val username: String,
    val passwordSha256Hex: String,
    val profile: UserProfile,
    val linkedPatientUid: String? = null,
    val dashboardFocusNote: String
)

object UatTestAccounts {

    private const val SALT = "SAGITA_V3_1_UAT_SALT:"

    val all: List<UatTestAccount> = listOf(
        UatTestAccount(
            username = "SAGITAHD-PASIEN",
            passwordSha256Hex = sha256("123456"),
            profile = UserProfile(
                uid = "uat_pasien_01",
                email = "sagitahd-pasien@uat.sagita.local",
                displayName = "Tn. Hendra Wijaya (Pasien HD)",
                role = UserRole.PASIEN,
                floor = FloorCode.FLOOR_1,
                team = TeamCode.TIM_A,
                active = true,
                managerUids = listOf("uat_sa_01"),
                legacyPjFlag = false,
                nipOrMrn = "RM-HD-1001"
            ),
            linkedPatientUid = "pt_floor1_tima_01",
            dashboardFocusNote = "Kuota cairan harian, catat minum mandiri, jadwal HD & instruksi dokter"
        ),
        UatTestAccount(
            username = "SAGITA-SA",
            passwordSha256Hex = sha256("123456"),
            profile = UserProfile(
                uid = "uat_sa_01",
                email = "sagita-sa@uat.sagita.local",
                displayName = "Eric Rahman Januar, S.Kep., Ners",
                role = UserRole.SUPER_ADMIN,
                floor = FloorCode.ALL,
                team = TeamCode.NONE,
                active = true,
                managerUids = listOf("uat_sa_01"),
                legacyPjFlag = false,
                nipOrMrn = "SADM-001"
            ),
            dashboardFocusNote = "Kontrol penuh 2 lantai, manajemen akun/pasien, audit logs & pratinjau 7 peran"
        ),
        UatTestAccount(
            username = "SAGITA-KARU",
            passwordSha256Hex = sha256("1233456"),
            profile = UserProfile(
                uid = "uat_karu_01",
                email = "sagita-karu@uat.sagita.local",
                displayName = "Ns. Ratna Dewi, S.Kep. (KARU)",
                role = UserRole.KARU,
                floor = FloorCode.ALL,
                team = TeamCode.NONE,
                active = true,
                managerUids = listOf("uat_sa_01"),
                legacyPjFlag = true,
                nipOrMrn = "KARU-001"
            ),
            dashboardFocusNote = "Supervisi Lantai 1 & 2, panggilan HD Non-Reguler cito, validasi BBK & ekspor ZIP"
        ),
        UatTestAccount(
            username = "SAGITA-PP",
            passwordSha256Hex = sha256("123456"),
            profile = UserProfile(
                uid = "uat_pp_f1_01",
                email = "sagita-pp@uat.sagita.local",
                displayName = "Ns. Dimas Pratama, S.Kep. (PP LT-1)",
                role = UserRole.PP,
                floor = FloorCode.FLOOR_1,
                team = TeamCode.NONE,
                active = true,
                managerUids = listOf("uat_sa_01", "uat_karu_01"),
                legacyPjFlag = false,
                nipOrMrn = "PP-LT1-01"
            ),
            dashboardFocusNote = "Validasi BBK final Lantai 1 (Tim A & Tim B) serta penerbitan instruksi keperawatan"
        ),
        UatTestAccount(
            username = "SAGITA-PA",
            passwordSha256Hex = sha256("123456"),
            profile = UserProfile(
                uid = "uat_pa_tima_01",
                email = "sagita-pa@uat.sagita.local",
                displayName = "Ns. Rina Marlina, A.Md.Kep. (PA Tim A)",
                role = UserRole.PA,
                floor = FloorCode.FLOOR_1,
                team = TeamCode.TIM_A,
                active = true,
                managerUids = listOf("uat_sa_01", "uat_karu_01", "uat_pp_f1_01"),
                legacyPjFlag = false,
                nipOrMrn = "PA-TIMA-01"
            ),
            dashboardFocusNote = "Pemantauan pasien Tim A, pencatatan asupan cairan & pengajuan usulan BBK"
        ),
        UatTestAccount(
            username = "SAGITA-DOKTER",
            passwordSha256Hex = sha256("123456"),
            profile = UserProfile(
                uid = "uat_dokter_01",
                email = "sagita-dokter@uat.sagita.local",
                displayName = "dr. Arif Nugroho, SpPD-KGH",
                role = UserRole.DOKTER,
                floor = FloorCode.ALL,
                team = TeamCode.NONE,
                active = true,
                managerUids = listOf("uat_sa_01"),
                legacyPjFlag = false,
                nipOrMrn = "DOK-KGH-01"
            ),
            dashboardFocusNote = "Penerbitan Clinical Orders (target IDWG, obat, resep HD) & validasi BBK klinis"
        ),
        UatTestAccount(
            username = "SAGITA-FARMASI",
            passwordSha256Hex = sha256("123456"),
            profile = UserProfile(
                uid = "uat_farmasi_01",
                email = "sagita-farmasi@uat.sagita.local",
                displayName = "apt. Nadia Kusuma, S.Farm.",
                role = UserRole.FARMASI,
                floor = FloorCode.ALL,
                team = TeamCode.NONE,
                active = true,
                managerUids = listOf("uat_sa_01"),
                legacyPjFlag = false,
                nipOrMrn = "FRM-KLIN-01"
            ),
            dashboardFocusNote = "Telaah resep, interaksi cairan/obat & verifikasi Clinical Orders (Farmasi Klinis)"
        )
    )

    /**
     * Authenticates a UAT test account using case-insensitive username OR NIP/MRN matching
     * and constant-time SHA-256 password verification.
     */
    fun authenticate(identifier: String, password: String): UatTestAccount? {
        val normalized = identifier.trim().uppercase()
        if (normalized.isEmpty()) return null
        val candidate = all.firstOrNull { acc ->
            acc.username.equals(normalized, ignoreCase = true) ||
                acc.profile.nipOrMrn?.equals(normalized, ignoreCase = true) == true
        } ?: return null
        val suppliedHash = sha256(password.trim())
        return if (MessageDigest.isEqual(
                candidate.passwordSha256Hex.toByteArray(Charsets.UTF_8),
                suppliedHash.toByteArray(Charsets.UTF_8)
            )
        ) {
            candidate
        } else {
            null
        }
    }

    fun patientAccounts(): List<UatTestAccount> = all.filter { it.profile.role == UserRole.PASIEN }

    fun staffAccounts(): List<UatTestAccount> = all.filter { it.profile.role != UserRole.PASIEN }

    internal fun sha256(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT + raw).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
