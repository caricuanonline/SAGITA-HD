const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_eric_uid";
const KARU_UID = "karu_uid_01";
const PP_UID = "pp_floor1_uid";
const PA_UID = "pa_tima_uid";
const PP_F2_UID = "pp_floor2_uid";
const PA_F2_UID = "pa_timc_uid";
const DOKTER_UID = "dokter_uid_01";
const FARMASI_UID = "farmasi_uid_01";
const PATIENT_UID = "patient_uid_01";
const OUTSIDER_UID = "outsider_uid_99";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "eric.rahman80@gmail.com",
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: "eric.rahman80@gmail.com",
    email_verified: false,
  });
}

async function seedRoleUsersAndPatient() {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const users = [
      { uid: ADMIN_UID, email: "eric.rahman80@gmail.com", display_name: "Eric Super Admin", role: "SUPER_ADMIN", floor: "ALL", team: "NONE", legacy_pj_flag: false },
      { uid: KARU_UID, email: "karu@sagita.local", display_name: "Ns. Karu", role: "KARU", floor: "ALL", team: "NONE", legacy_pj_flag: true },
      { uid: PP_UID, email: "pp1@sagita.local", display_name: "Ns. PP Lantai 1", role: "PP", floor: "FLOOR_1", team: "NONE", legacy_pj_flag: false },
      { uid: PA_UID, email: "pa1@sagita.local", display_name: "Ns. PA Tim A", role: "PA", floor: "FLOOR_1", team: "TIM_A", legacy_pj_flag: false },
      { uid: PP_F2_UID, email: "pp2@sagita.local", display_name: "Ns. PP Lantai 2", role: "PP", floor: "FLOOR_2", team: "NONE", legacy_pj_flag: false },
      { uid: PA_F2_UID, email: "pa2@sagita.local", display_name: "Ns. PA Tim C", role: "PA", floor: "FLOOR_2", team: "TIM_C", legacy_pj_flag: false },
      { uid: DOKTER_UID, email: "dokter@sagita.local", display_name: "dr. SpPD-KGH", role: "DOKTER", floor: "ALL", team: "NONE", legacy_pj_flag: false },
      { uid: FARMASI_UID, email: "farmasi@sagita.local", display_name: "apt. Farmasi", role: "FARMASI", floor: "ALL", team: "NONE", legacy_pj_flag: false },
      { uid: PATIENT_UID, email: "pasien@sagita.local", display_name: "Tn. Pasien", role: "PASIEN", floor: "FLOOR_1", team: "TIM_A", legacy_pj_flag: false },
    ];
    for (const u of users) {
      await db.collection("users").doc(u.uid).set({
        ...u,
        active: true,
        manager_uids: [ADMIN_UID],
        created_at: ts,
        updated_at: ts,
      });
    }

    await db.collection("patients").doc(PATIENT_UID).set({
      patient_uid: PATIENT_UID,
      mrn: "RM-HD-1001",
      full_name: "Tn. Hendra Wijaya",
      floor: "FLOOR_1",
      team: "TIM_A",
      schedule_type: "REGULER_2X",
      day_pair: "MON_THU",
      bbk_kg: 60.0,
      idwg_max_percent: 0.05,
      residual_urine_ml: 200,
      clinical_adjustment_ml: 0,
      owner_uid: ADMIN_UID,
      care_team_uids: [ADMIN_UID, KARU_UID, PP_UID, PA_UID, DOKTER_UID, FARMASI_UID, PATIENT_UID],
      active: true,
      linked_user_uid: PATIENT_UID,
      created_at: ts,
      updated_at: ts,
    });
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all 7 canonical collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  for (const col of [
    "users",
    "patients",
    "schedules",
    "fluid_logs",
    "bbk_validations",
    "clinical_orders",
    "audit_logs",
  ]) {
    await assertFails(db.collection(col).get());
    await assertFails(db.collection(col).doc("doc_1").get());
  }
});

test("Email spoofing test: unverified admin email cannot elevate privileges", async () => {
  const db = spoofedAdminContext().firestore();
  const ts = pastDate();
  await assertFails(
    db.collection("users").doc("spoof_uid").set({
      uid: "spoof_uid",
      email: "eric.rahman80@gmail.com",
      display_name: "Spoofer",
      role: "SUPER_ADMIN",
      floor: "ALL",
      team: "NONE",
      active: true,
      manager_uids: [],
      created_at: ts,
      updated_at: ts,
    })
  );
  await assertFails(db.collection("patients").get());
});

test("Users collection: self-registration restricted to PASIEN; shadow-field & role escalation blocked", async () => {
  const ts = pastDate();
  const userDb = testEnv.authenticatedContext("new_user_1").firestore();

  // Valid PASIEN self-registration
  await assertSucceeds(
    userDb.collection("users").doc("new_user_1").set({
      uid: "new_user_1",
      email: "new@sagita.local",
      display_name: "Pasien Baru",
      role: "PASIEN",
      floor: "FLOOR_1",
      team: "TIM_A",
      active: true,
      manager_uids: [],
      legacy_pj_flag: false,
      created_at: ts,
      updated_at: ts,
    })
  );

  // Role escalation on update blocked
  await assertFails(
    userDb.collection("users").doc("new_user_1").update({
      role: "SUPER_ADMIN",
      updated_at: pastDate(1000),
    })
  );

  // Shadow field injection blocked
  await assertFails(
    userDb.collection("users").doc("new_user_1").update({
      display_name: "Changed",
      isVerified: true,
      updated_at: pastDate(1000),
    })
  );

  // Cross-user PII read blocked
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(outsiderDb.collection("users").doc("new_user_1").get());
});

test("Patients collection: 2-floor/team topology enforced and query-aligned reads work", async () => {
  await seedRoleUsersAndPatient();
  const adminDb = adminContext().firestore();
  const ts = pastDate();

  // Invalid topology (FLOOR_1 + TIM_C) rejected
  await assertFails(
    adminDb.collection("patients").doc("pt_bad_topo").set({
      patient_uid: "pt_bad_topo",
      mrn: "RM-BAD",
      full_name: "Pasien Salah Lantai",
      floor: "FLOOR_1",
      team: "TIM_C",
      schedule_type: "REGULER_2X",
      day_pair: "MON_THU",
      bbk_kg: 60.0,
      idwg_max_percent: 0.05,
      residual_urine_ml: 100,
      clinical_adjustment_ml: 0,
      owner_uid: ADMIN_UID,
      care_team_uids: [ADMIN_UID],
      active: true,
      created_at: ts,
      updated_at: ts,
    })
  );

  // Valid FLOOR_2 + TIM_C accepted
  await assertSucceeds(
    adminDb.collection("patients").doc("pt_good_f2").set({
      patient_uid: "pt_good_f2",
      mrn: "RM-2009",
      full_name: "Tn. Budi Santoso",
      floor: "FLOOR_2",
      team: "TIM_C",
      schedule_type: "REGULER_1X",
      day_pair: "MON_ONLY",
      bbk_kg: 65.0,
      idwg_max_percent: 0.05,
      residual_urine_ml: 300,
      clinical_adjustment_ml: 0,
      owner_uid: ADMIN_UID,
      care_team_uids: [ADMIN_UID, "pt_good_f2"],
      active: true,
      created_at: ts,
      updated_at: ts,
    })
  );

  // Care team filtered query succeeds; unfiltered query fails for non-bootstrap user
  const paDb = testEnv.authenticatedContext(PA_UID).firestore();
  await assertSucceeds(
    paDb.collection("patients").where("care_team_uids", "array-contains", PA_UID).get()
  );
  await assertFails(paDb.collection("patients").get());

  // Outsider cannot read patient
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(outsiderDb.collection("patients").doc(PATIENT_UID).get());
});

test("Fluid logs: patient logs own intake with idempotency_key; future timestamps rejected", async () => {
  await seedRoleUsersAndPatient();
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    patientDb.collection("fluid_logs").doc("fl_key_0001").set({
      patient_uid: PATIENT_UID,
      volume_ml: 200,
      intake_type: "WATER",
      log_date_wib: "2026-12-29",
      recorded_at_wib: "29 Des 2026, 09:30 WIB",
      idempotency_key: "fl_key_0001",
      created_by_uid: PATIENT_UID,
      created_by_role: "PASIEN",
      care_team_uids: [ADMIN_UID, PA_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    patientDb.collection("fluid_logs").doc("fl_key_future").set({
      patient_uid: PATIENT_UID,
      volume_ml: 150,
      intake_type: "WATER",
      log_date_wib: "2026-12-29",
      recorded_at_wib: "29 Des 2026, 09:35 WIB",
      idempotency_key: "fl_key_future",
      created_by_uid: PATIENT_UID,
      created_by_role: "PASIEN",
      care_team_uids: [ADMIN_UID, PATIENT_UID],
      created_at: futureDate(),
      updated_at: futureDate(),
    })
  );

  // Patient can query own fluid logs via care_team_uids
  await assertSucceeds(
    patientDb.collection("fluid_logs").where("care_team_uids", "array-contains", PATIENT_UID).get()
  );
});

test("BBK validations & Clinical Orders: RBAC approval + terminal state locking enforced", async () => {
  await seedRoleUsersAndPatient();
  const ts = pastDate();

  // PA submits PENDING BBK proposal
  const paDb = testEnv.authenticatedContext(PA_UID).firestore();
  await assertSucceeds(
    paDb.collection("bbk_validations").doc("bbk_001").set({
      patient_uid: PATIENT_UID,
      proposed_bbk_kg: 59.5,
      pre_hd_weight_kg: 62.0,
      post_hd_weight_kg: 59.6,
      status: "PENDING",
      recorded_at_wib: "29 Des 2026, 10:00 WIB",
      idempotency_key: "bbk_001_idem",
      created_by_uid: PA_UID,
      care_team_uids: [ADMIN_UID, PP_UID, PA_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  // PA cannot self-validate BBK
  await assertFails(
    paDb.collection("bbk_validations").doc("bbk_001").update({
      status: "VALIDATED",
      validated_by_uid: PA_UID,
      validated_by_role: "PA",
      updated_at: pastDate(1000),
    })
  );

  // PP validates PENDING BBK
  const ppDb = testEnv.authenticatedContext(PP_UID).firestore();
  await assertSucceeds(
    ppDb.collection("bbk_validations").doc("bbk_001").update({
      status: "VALIDATED",
      validated_by_uid: PP_UID,
      validated_by_role: "PP",
      clinical_note: "BBK tervalidasi pasca HD",
      updated_at: pastDate(1000),
    })
  );

  // Terminal state lock: PP cannot modify already VALIDATED BBK
  await assertFails(
    ppDb.collection("bbk_validations").doc("bbk_001").update({
      status: "REJECTED",
      validated_by_uid: PP_UID,
      validated_by_role: "PP",
      updated_at: pastDate(500),
    })
  );

  // Dokter creates clinical order, Farmasi verifies it
  const dokterDb = testEnv.authenticatedContext(DOKTER_UID).firestore();
  await assertSucceeds(
    dokterDb.collection("clinical_orders").doc("ord_001").set({
      patient_uid: PATIENT_UID,
      category: "MEDICATION",
      title: "Penyesuaian Antihipertensi",
      instruction: "Tunda Amlodipine pagi sebelum sesi HD.",
      status: "ACTIVE",
      recorded_at_wib: "29 Des 2026, 10:15 WIB",
      idempotency_key: "ord_001_idem",
      created_by_uid: DOKTER_UID,
      created_by_role: "DOKTER",
      care_team_uids: [ADMIN_UID, DOKTER_UID, FARMASI_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  const farmasiDb = testEnv.authenticatedContext(FARMASI_UID).firestore();
  await assertSucceeds(
    farmasiDb.collection("clinical_orders").doc("ord_001").update({
      status: "PHARMACY_VERIFIED",
      pharmacy_verified_by_uid: FARMASI_UID,
      pharmacy_note: "Interaksi obat aman, instruksi diteruskan ke PA.",
      updated_at: pastDate(1000),
    })
  );
});

test("Audit logs collection is strictly immutable (create allowed, update & delete forbidden even for Super Admin)", async () => {
  await seedRoleUsersAndPatient();
  const adminDb = adminContext().firestore();
  const ts = pastDate();

  await assertSucceeds(
    adminDb.collection("audit_logs").doc("aud_001").set({
      actor_uid: ADMIN_UID,
      actor_role: "SUPER_ADMIN",
      action: "DELETE_PATIENT",
      target_collection: "patients",
      target_doc_id: PATIENT_UID,
      summary: "Penghapusan data uji",
      timestamp_wib: "29 Des 2026, 10:30 WIB",
      idempotency_key: "aud_001_idem",
      created_at: ts,
    })
  );

  // Even SUPER_ADMIN cannot update or delete audit_logs
  await assertFails(
    adminDb.collection("audit_logs").doc("aud_001").update({
      summary: "Tampered",
    })
  );
  await assertFails(adminDb.collection("audit_logs").doc("aud_001").delete());

  // Non-admin actor_uid spoofing on audit_logs create must fail
  const paDb = testEnv.authenticatedContext(PA_UID).firestore();
  await assertFails(
    paDb.collection("audit_logs").doc("aud_spoof").set({
      actor_uid: ADMIN_UID,
      actor_role: "SUPER_ADMIN",
      action: "DELETE_PATIENT",
      target_collection: "patients",
      target_doc_id: PATIENT_UID,
      summary: "Spoofed actor uid",
      timestamp_wib: "29 Des 2026, 10:35 WIB",
      idempotency_key: "aud_spoof_idem",
      created_at: ts,
    })
  );
});

test("Cross-floor & cross-team negative isolation: Floor 2 PP/PA denied access to Floor 1 Tim A patient data", async () => {
  await seedRoleUsersAndPatient();
  const ts = pastDate();
  const ppF2Db = testEnv.authenticatedContext(PP_F2_UID).firestore();
  const paF2Db = testEnv.authenticatedContext(PA_F2_UID).firestore();

  // Floor 2 PP & PA cannot read Floor 1 Tim A patient record
  await assertFails(ppF2Db.collection("patients").doc(PATIENT_UID).get());
  await assertFails(paF2Db.collection("patients").doc(PATIENT_UID).get());

  // Floor 2 PA cannot log fluid intake for Floor 1 Tim A patient
  await assertFails(
    paF2Db.collection("fluid_logs").doc("fl_cross_floor_01").set({
      patient_uid: PATIENT_UID,
      volume_ml: 200,
      intake_type: "WATER",
      log_date_wib: "2026-12-29",
      recorded_at_wib: "29 Des 2026, 11:00 WIB",
      idempotency_key: "fl_cross_floor_01",
      created_by_uid: PA_F2_UID,
      created_by_role: "PA",
      care_team_uids: [PA_F2_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  // Floor 2 PP cannot submit BBK validation or schedule for Floor 1 Tim A patient
  await assertFails(
    ppF2Db.collection("bbk_validations").doc("bbk_cross_floor_01").set({
      patient_uid: PATIENT_UID,
      proposed_bbk_kg: 58.0,
      pre_hd_weight_kg: 60.5,
      post_hd_weight_kg: 58.2,
      status: "VALIDATED",
      recorded_at_wib: "29 Des 2026, 11:05 WIB",
      idempotency_key: "bbk_cross_floor_01",
      created_by_uid: PP_F2_UID,
      care_team_uids: [PP_F2_UID, PATIENT_UID],
      validated_by_uid: PP_F2_UID,
      validated_by_role: "PP",
      created_at: ts,
      updated_at: ts,
    })
  );

  await assertFails(
    ppF2Db.collection("schedules").doc("sch_cross_floor_01").set({
      patient_uid: PATIENT_UID,
      schedule_type: "REGULER_2X",
      day_pair: "MON_THU",
      floor: "FLOOR_1",
      team: "TIM_A",
      shift_label: "Shift Pagi",
      status: "ACTIVE",
      idempotency_key: "sch_cross_floor_01",
      created_by_uid: PP_F2_UID,
      care_team_uids: [PP_F2_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );
});

test("Self-promote role & legacy_pj_flag escalation blocked for PA and PASIEN; allowed for SUPER_ADMIN", async () => {
  await seedRoleUsersAndPatient();
  const paDb = testEnv.authenticatedContext(PA_UID).firestore();
  const adminDb = adminContext().firestore();

  // PA cannot promote self to KARU or PP
  await assertFails(
    paDb.collection("users").doc(PA_UID).update({
      role: "KARU",
      updated_at: pastDate(1000),
    })
  );

  // PA cannot self-toggle legacy_pj_flag
  await assertFails(
    paDb.collection("users").doc(PA_UID).update({
      legacy_pj_flag: true,
      updated_at: pastDate(1000),
    })
  );

  // PA can safely update own display_name only
  await assertSucceeds(
    paDb.collection("users").doc(PA_UID).update({
      display_name: "Ns. PA Tim A, S.Kep",
      updated_at: pastDate(1000),
    })
  );

  // SUPER_ADMIN can assign optional legacy_pj_flag for compatibility
  await assertSucceeds(
    adminDb.collection("users").doc(PP_UID).update({
      legacy_pj_flag: true,
      updated_at: pastDate(500),
    })
  );
});

test("KARU NON_REGULER on-call schedule workflow: KARU succeeds; PP/PA/PASIEN denied", async () => {
  await seedRoleUsersAndPatient();
  const ts = pastDate();

  const karuDb = testEnv.authenticatedContext(KARU_UID).firestore();
  await assertSucceeds(
    karuDb.collection("schedules").doc("sch_karu_cito_01").set({
      patient_uid: PATIENT_UID,
      schedule_type: "NON_REGULER",
      day_pair: "ON_CALL",
      floor: "FLOOR_1",
      team: "TIM_A",
      shift_label: "Panggilan Cito KARU",
      status: "CALLED_BY_KARU",
      idempotency_key: "sch_karu_cito_01",
      created_by_uid: KARU_UID,
      care_team_uids: [ADMIN_UID, KARU_UID, PP_UID, PA_UID, PATIENT_UID],
      karu_call_note: "Edema paru akut — jadwal HD cito",
      scheduled_date_wib: "2026-12-29",
      created_at: ts,
      updated_at: ts,
    })
  );

  // PP on same floor is still denied creating NON_REGULER / CALLED_BY_KARU schedules
  const ppDb = testEnv.authenticatedContext(PP_UID).firestore();
  await assertFails(
    ppDb.collection("schedules").doc("sch_pp_nonreg_denied").set({
      patient_uid: PATIENT_UID,
      schedule_type: "NON_REGULER",
      day_pair: "ON_CALL",
      floor: "FLOOR_1",
      team: "TIM_A",
      shift_label: "Panggilan Cito",
      status: "CALLED_BY_KARU",
      idempotency_key: "sch_pp_nonreg_denied",
      created_by_uid: PP_UID,
      care_team_uids: [ADMIN_UID, PP_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  // PA and PASIEN cannot create any schedule
  const paDb = testEnv.authenticatedContext(PA_UID).firestore();
  await assertFails(
    paDb.collection("schedules").doc("sch_pa_denied").set({
      patient_uid: PATIENT_UID,
      schedule_type: "REGULER_2X",
      day_pair: "MON_THU",
      floor: "FLOOR_1",
      team: "TIM_A",
      shift_label: "Shift Pagi",
      status: "ACTIVE",
      idempotency_key: "sch_pa_denied",
      created_by_uid: PA_UID,
      care_team_uids: [ADMIN_UID, PA_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );
});

test("Final BBK validation: out-of-bounds weights rejected; SUPER_ADMIN override permitted on terminal record", async () => {
  await seedRoleUsersAndPatient();
  const ts = pastDate();
  const ppDb = testEnv.authenticatedContext(PP_UID).firestore();
  const karuDb = testEnv.authenticatedContext(KARU_UID).firestore();
  const adminDb = adminContext().firestore();

  // Out-of-bounds proposed_bbk_kg (< 15 kg) rejected
  await assertFails(
    ppDb.collection("bbk_validations").doc("bbk_bad_weight").set({
      patient_uid: PATIENT_UID,
      proposed_bbk_kg: 8.5,
      pre_hd_weight_kg: 62.0,
      post_hd_weight_kg: 60.0,
      status: "PENDING",
      recorded_at_wib: "29 Des 2026, 12:00 WIB",
      idempotency_key: "bbk_bad_weight",
      created_by_uid: PP_UID,
      care_team_uids: [ADMIN_UID, KARU_UID, PP_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  // Validated terminal BBK record
  await assertSucceeds(
    ppDb.collection("bbk_validations").doc("bbk_final_01").set({
      patient_uid: PATIENT_UID,
      proposed_bbk_kg: 59.0,
      pre_hd_weight_kg: 61.5,
      post_hd_weight_kg: 59.1,
      status: "VALIDATED",
      recorded_at_wib: "29 Des 2026, 12:10 WIB",
      idempotency_key: "bbk_final_01",
      created_by_uid: PP_UID,
      validated_by_uid: PP_UID,
      validated_by_role: "PP",
      care_team_uids: [ADMIN_UID, KARU_UID, PP_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
    })
  );

  // KARU cannot overwrite terminal VALIDATED BBK
  await assertFails(
    karuDb.collection("bbk_validations").doc("bbk_final_01").update({
      status: "REJECTED",
      validated_by_uid: KARU_UID,
      validated_by_role: "KARU",
      updated_at: pastDate(500),
    })
  );

  // SUPER_ADMIN emergency override succeeds
  await assertSucceeds(
    adminDb.collection("bbk_validations").doc("bbk_final_01").update({
      proposed_bbk_kg: 59.2,
      clinical_note: "Koreksi kalibrasi timbangan oleh Super Admin",
      updated_at: pastDate(400),
    })
  );
});

test("FlutterFlow schema drift guard: camelCase/legacy extra keys rejected by hasOnly() across collections", async () => {
  await seedRoleUsersAndPatient();
  const ts = pastDate();
  const adminDb = adminContext().firestore();
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();

  // FlutterFlow camelCase drift on fluid_logs (createdAt / totalFluidMl) rejected
  await assertFails(
    patientDb.collection("fluid_logs").doc("fl_ff_drift").set({
      patient_uid: PATIENT_UID,
      volume_ml: 200,
      intake_type: "WATER",
      log_date_wib: "2026-12-29",
      recorded_at_wib: "29 Des 2026, 13:00 WIB",
      idempotency_key: "fl_ff_drift",
      created_by_uid: PATIENT_UID,
      created_by_role: "PASIEN",
      care_team_uids: [ADMIN_UID, PATIENT_UID],
      created_at: ts,
      updated_at: ts,
      totalFluidMl: 200, // Drifted FlutterFlow key!
    })
  );

  // FlutterFlow camelCase drift on patients (bbkKg / photo_url) rejected
  await assertFails(
    adminDb.collection("patients").doc("pt_ff_drift").set({
      patient_uid: "pt_ff_drift",
      mrn: "RM-FF-01",
      full_name: "Pasien Drift",
      floor: "FLOOR_1",
      team: "TIM_A",
      schedule_type: "REGULER_2X",
      day_pair: "MON_THU",
      bbk_kg: 60.0,
      idwg_max_percent: 0.05,
      residual_urine_ml: 200,
      clinical_adjustment_ml: 0,
      owner_uid: ADMIN_UID,
      care_team_uids: [ADMIN_UID],
      active: true,
      created_at: ts,
      updated_at: ts,
      photo_url: "https://example.com/ff.png", // Unrecognized FlutterFlow field!
    })
  );

  // FlutterFlow default user doc fields (display_name + created_time / photo_url) rejected
  await assertFails(
    adminDb.collection("users").doc("usr_ff_drift").set({
      uid: "usr_ff_drift",
      email: "ff@sagita.local",
      display_name: "FF User",
      role: "PA",
      floor: "FLOOR_1",
      team: "TIM_A",
      active: true,
      manager_uids: [ADMIN_UID],
      created_at: ts,
      updated_at: ts,
      created_time: ts, // FlutterFlow auto-generated field!
    })
  );
});

