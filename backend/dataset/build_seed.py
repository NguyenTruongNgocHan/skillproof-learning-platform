#!/usr/bin/env python3
"""Build a deterministic PostgreSQL seed for the SkillProof V001-V027 baseline.

This generator only writes SQL. It does not connect to, migrate, or modify a DB.
Input: curated OULAD CSV samples and 300 CommonsenseQA train rows in source_samples/.
"""
from __future__ import annotations

import csv
import hashlib
import json
import uuid
from collections import defaultdict
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "source_samples"
OUT = ROOT / "seed_data.sql"
FIXTURE_ROOT = ROOT / "object_fixtures"
N = 100
NS = uuid.UUID("7a17cb9a-331a-4a57-857b-ec247447cdb2")


def uid(kind: str, key: object) -> str:
    return str(uuid.uuid5(NS, f"skillproof-v1-v12:{kind}:{key}"))


def q(s: str) -> str:
    return "'" + str(s).replace("'", "''") + "'"


def val(v):
    if v is None:
        return "NULL"
    if isinstance(v, Raw):
        return v.sql
    if isinstance(v, bool):
        return "TRUE" if v else "FALSE"
    if isinstance(v, (int, float)):
        return str(v)
    if isinstance(v, (dict, list)):
        return q(json.dumps(v, ensure_ascii=False, separators=(",", ":"))) + "::jsonb"
    return q(v)


class Raw:
    def __init__(self, sql: str):
        self.sql = sql


sql: list[str] = [
    "-- SkillProof V001-V027 deterministic local demo seed",
    "-- Battle skill runtime marker: DB_DERIVED_V3",
    "-- Synthetic rows are labelled in README; imported source values remain OULAD/CommonsenseQA samples.",
    "BEGIN;",
    "SET CONSTRAINTS ALL DEFERRED;",
]
counts: dict[str, int] = defaultdict(int)


def insert(table: str, columns: list[str], rows: list[tuple | list], *, conflict: bool = True):
    if not rows:
        return
    for row_number, row in enumerate(rows, start=1):
        if len(row) != len(columns):
            raise ValueError(f"{table} row {row_number}: {len(row)} values for {len(columns)} columns")
    sql.append(f"INSERT INTO {table} ({', '.join(columns)}) VALUES")
    sql.append(",\n".join("  (" + ", ".join(val(x) for x in row) + ")" for row in rows))
    sql.append("ON CONFLICT DO NOTHING;" if conflict else ";")
    counts[table] += len(rows)


def read_csv(name: str) -> list[dict[str, str]]:
    with (SRC / name).open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


# External, anonymized learner/course identifiers are mapped to synthetic login identities.
student_rows = read_csv("oulad_studentInfo.csv")
registration_rows = read_csv("oulad_studentRegistration.csv")
activity_rows = read_csv("oulad_studentVle.csv")
course_rows = read_csv("oulad_courses.csv")
vle_rows = read_csv("oulad_vle.csv")
question_rows = read_csv("commonsenseqa_300_normalized.csv")
if len(question_rows) < N or len(student_rows) < N or len(registration_rows) < N:
    raise SystemExit("Input samples must each contain at least 100 usable rows")

students = []
for r in student_rows:
    sid = r["id_student"]
    if sid not in students:
        students.append(sid)
students = students[:250]
student_id = {s: uid("oulad-user", s) for s in students}

modules = sorted({r["code_module"] for r in course_rows})
presentations = sorted({(r["code_module"], r["code_presentation"]) for r in course_rows})
module_course_id = {m: uid("oulad-course", m) for m in modules}
presentation_version_id = {
    (m, p): uid("oulad-course-version", f"{m}:{p}") for m, p in presentations
}
demo_course_id = {("org", i): uid("course", f"org:{i}") for i in range(1, N + 1)}
demo_course_id.update({("ind", i): uid("course", f"ind:{i}") for i in range(1, N + 1)})
demo_version_id = {k: uid("course-version", f"{k[0]}:{k[1]}") for k in demo_course_id}
demo_version_id.update({("oulad", i): presentation_version_id[p] for i, p in enumerate(presentations, 1)})
module_id = {v: uid("course-module", v) for v in demo_version_id.values()}
lesson_id = {v: uid("course-lesson", v) for v in demo_version_id.values()}
resource_for_version = {v: uid("library-resource", f"course:{v}") for v in demo_version_id.values()}

organizers = [uid("user", f"organizer:{i}") for i in range(1, N + 1)]
synthetic_learners = [uid("user", f"learner:{i}") for i in range(1, N + 1)]
admins = [uid("user", f"admin:{i}") for i in range(1, 11)]
organizations = [uid("organization", i) for i in range(1, N + 1)]
revisions = [uid("organization-revision", i) for i in range(1, N + 1)]
owner_memberships = [uid("organization-membership", f"owner:{i}") for i in range(1, N + 1)]
staff_memberships = [uid("organization-membership", f"staff:{i}") for i in range(1, N + 1)]
assets = [uid("media-asset", i) for i in range(1, N + 1)]
questions = [uid("question", question_rows[i - 1]["source_id"]) for i in range(1, 201)]
question_versions = [uid("question-version", question_rows[i - 1]["source_id"]) for i in range(1, 201)]
skills = [uid("skill", i) for i in range(1, N + 1)]
skill_domains = [uid("skill-domain", i) for i in range(1, N + 1)]
bank_id_expr = "(SELECT id FROM question_bank WHERE singleton_key=TRUE)"

now = "now()"
future = "now() + interval '365 days'"
past = "now() - interval '3 days'"

# V001 — Accounts, auth, organizations and grants.
account_rows = []
for i, s in enumerate(students, 1):
    account_rows.append((student_id[s], f"oulad-{s}@seed.skillproof.invalid", Raw("crypt('DemoOnly!Seed2026', gen_salt('bf', 10))"), f"OULAD learner {i:03d}", "LEARNER", "ACTIVE", Raw(now), "Imported anonymized learning sample", None, "en-GB", "Europe/London", 0, None, None, Raw(now), Raw(now)))
for i in range(1, N + 1):
    account_rows.append((synthetic_learners[i-1], f"learner{i:03d}@seed.skillproof.invalid", Raw("crypt('DemoOnly!Seed2026', gen_salt('bf', 10))"), f"Demo Learner {i:03d}", "LEARNER", "ACTIVE", Raw(now), None, None, "vi-VN", "Asia/Ho_Chi_Minh", 0, None, None, Raw(now), Raw(now)))
for i in range(1, N + 1):
    account_rows.append((organizers[i-1], f"organizer{i:03d}@seed.skillproof.invalid", Raw("crypt('DemoOnly!Seed2026', gen_salt('bf', 10))"), f"Demo Organizer {i:03d}", "ORGANIZER", "ACTIVE", Raw(now), None, None, "vi-VN", "Asia/Ho_Chi_Minh", 0, None, None, Raw(now), Raw(now)))
for i, u in enumerate(admins, 1):
    account_rows.append((u, f"admin{i:02d}@seed.skillproof.invalid", Raw("crypt('DemoOnly!Seed2026', gen_salt('bf', 10))"), f"Demo Admin {i:02d}", "ADMIN", "ACTIVE", Raw(now), None, None, "vi-VN", "Asia/Ho_Chi_Minh", 0, None, None, Raw(now), Raw(now)))
insert("user_account", ["id","email","password_hash","display_name","role","status","email_verified_at","headline","bio","locale","timezone","failed_login_count","locked_until","last_login_at","created_at","updated_at"], account_rows)

oulad_user_ids = [student_id[s] for s in students]
learners = oulad_user_ids[:200] + synthetic_learners
auth_sessions = [uid("auth-session", i) for i in range(1, N + 1)]
insert("auth_session", ["id","user_account_id","user_agent","ip_address","created_at","last_seen_at","expires_at","revoked_at"], [
    (auth_sessions[i-1], learners[i-1], "SkillProof seed client", f"192.0.2.{i%250+1}", Raw(past), Raw(now), Raw(future), None) for i in range(1,N+1)])
insert("auth_token", ["id","user_account_id","session_id","token_type","token_hash","family_id","replaced_by_id","created_at","expires_at","consumed_at","revoked_at"], [
    (uid("auth-token",i), learners[i-1], auth_sessions[i-1], "REFRESH", hashlib.sha512(f"refresh:{i}".encode()).hexdigest(), uid("token-family",i), None, Raw(now), Raw(future), None, None) for i in range(1,N+1)])
insert("oauth_account", ["id","user_account_id","provider","provider_subject","provider_email","created_at"], [
    (uid("oauth",i), learners[i-1], "GOOGLE", f"seed-subject-{i:04d}", f"learner{i:03d}@seed.skillproof.invalid", Raw(now)) for i in range(1,N+1)])
insert("security_audit_event", ["id","user_account_id","event_type","outcome","subject","ip_address","user_agent","details","occurred_at"], [
    (uid("security-audit",i), learners[i-1], "LOGIN", "SUCCESS", f"learner{i:03d}@seed.skillproof.invalid", f"192.0.2.{i%250+1}", "SkillProof seed client", {"source":"demo_seed"}, Raw(now)) for i in range(1,N+1)])
insert("learner_preferences", ["user_id","career_goal","target_role","experience_level","weekly_goal_minutes","personalization_enabled","exploration_mode","updated_at"], [
    (learners[i-1], "Build foundational skills", "Learner demo", "BEGINNER", 240, True, True, Raw(now)) for i in range(1,N+1)])
insert("learner_interest", ["id","user_id","label","source","created_at"], [
    (uid("learner-interest",i), learners[i-1], f"OULAD module {modules[(i-1)%len(modules)]}", "USER_CONFIRMED_AI", Raw(now)) for i in range(1,N+1)])

insert("organization", ["id","owner_user_id","status","current_revision_id","created_at","updated_at"], [
    (organizations[i-1], organizers[i-1], "APPROVED", None, Raw(now), Raw(now)) for i in range(1,N+1)])
insert("organization_revision", ["id","organization_id","revision_no","status","legal_name","display_name","website_url","industry","country_code","registration_number","contact_name","contact_email","contact_phone","submitted_at","decided_at","reviewer_user_id","decision_reason","created_at"], [
    (revisions[i-1], organizations[i-1], 1, "APPROVED", f"Demo Organization {i:03d} Ltd", f"Demo Organization {i:03d}", f"https://org{i:03d}.example.invalid", "Education", "VN", f"SEED-{i:06d}", f"Organizer {i:03d}", f"organizer{i:03d}@seed.skillproof.invalid", f"+840000{i:04d}", Raw(past), Raw(now), admins[(i-1)%len(admins)], "Approved synthetic demo profile", Raw(now)) for i in range(1,N+1)])
sql.append("UPDATE organization o SET current_revision_id=r.id FROM organization_revision r WHERE o.id=r.organization_id AND o.current_revision_id IS NULL;")
membership_rows=[]
for i in range(1,N+1):
    membership_rows.append((owner_memberships[i-1], organizations[i-1], organizers[i-1], "ACTIVE", Raw(now)))
    second_user=organizers[i%N]
    membership_rows.append((staff_memberships[i-1], organizations[i-1], second_user, "ACTIVE", Raw(now)))
insert("organization_membership", ["id","organization_id","user_id","status","joined_at"], membership_rows)
insert("organization_invitation", ["id","organization_id","invited_by_user_id","invitee_email","token_hash","status","accepted_by_user_id","created_at","expires_at","responded_at"], [
    (uid("organization-invitation",i), organizations[i-1], organizers[i-1], f"learner{i:03d}@seed.skillproof.invalid", hashlib.sha512(f"org-invite:{i}".encode()).hexdigest(), "ACCEPTED", synthetic_learners[i-1], Raw(past), Raw(future), Raw(now)) for i in range(1,N+1)])
insert("organization_membership", ["id","organization_id","user_id","status","joined_at"], [
    (uid("organization-membership", f"invitee:{i}"), organizations[i-1], synthetic_learners[i-1], "ACTIVE", Raw(now)) for i in range(1,N+1)])
authority_names=["MANAGE_PROFILE","MANAGE_MEMBERS","MANAGE_CONTENT","MANAGE_PRICING","VIEW_ANALYTICS","GRADE_COURSES","ISSUE_CERTIFICATES","MANAGE_FEEDBACK"]
insert("organization_authority_grant", ["id","membership_id","authority","granted_by_user_id","active","granted_at","revoked_at"], [
    (uid("authority",i), staff_memberships[i-1], authority_names[(i-1)%len(authority_names)], organizers[i-1], True, Raw(now), None) for i in range(1,N+1)])

# V002 — Object metadata, assets, uploads and shared library.
storage_objects=[uid("media-object",i) for i in range(1,2*N+1)]
FIXTURE_ROOT.mkdir(exist_ok=True)
available_fixture_rows=[]
for i in range(1,N+1):
    payload=hashlib.shake_256(f"SkillProof local demo media placeholder {i}".encode()).digest(4096+i)
    path=FIXTURE_ROOT/"seed"/"available"/f"{i:04d}.bin"
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(payload)
    available_fixture_rows.append((i,payload))
insert("media_storage_object", ["id","storage_provider","bucket_name","object_key","object_version","checksum_sha256","byte_size","content_type","status","created_at"], [
    (storage_objects[i-1], "MINIO", "skillproof-media", f"seed/available/{i:04d}.bin", None, hashlib.sha256(payload).hexdigest(), len(payload), "application/octet-stream", "AVAILABLE", Raw(now)) for i,payload in available_fixture_rows] + [
    (storage_objects[N+i-1], "MINIO", "skillproof-media", f"seed/cleanup/{i:04d}.bin", None, hashlib.sha256(f"seed-cleanup-{i}".encode()).hexdigest(), 1024+i, "application/octet-stream", "DELETE_PENDING", Raw(now)) for i in range(1,N+1)])
insert("media_asset", ["id","storage_object_id","uploaded_by_user_id","original_filename","media_type","visibility","created_at"], [
    (assets[i-1], storage_objects[i-1], learners[(i-1)%len(learners)], f"seed-asset-{i:04d}.bin", ["IMAGE","DOCUMENT","VIDEO","AUDIO"][i%4], "PUBLIC", Raw(now)) for i in range(1,N+1)])
insert("direct_upload_ticket", ["id","requested_by_user_id","storage_object_id","object_key","expected_content_type","expected_byte_size","status","expires_at","completed_at","created_at"], [
    (uid("upload-ticket",i), learners[i-1], None, f"seed/upload-ticket/{i:04d}", "application/pdf", 2048+i, "ISSUED", Raw(future), None, Raw(now)) for i in range(1,N+1)])
insert("media_cleanup_task", ["id","storage_object_id","status","scheduled_at","attempts","last_error","completed_at"], [
    (uid("cleanup-task",i), storage_objects[N+i-1], "PENDING", Raw(future), 0, None, None) for i in range(1,N+1)])

# V004 — Global question pool and taxonomy. The migration has already inserted its one singleton bank row.
insert("skill_domain", ["id","code","name","description","active"], [
    (skill_domains[i-1], f"DEMO_DOMAIN_{i:03d}", f"Demo subject domain {i:03d}", "Synthetic taxonomy bucket for seed coverage", True) for i in range(1,N+1)])
insert("skill", ["id","domain_id","code","name","description","active"], [
    (skills[i-1], skill_domains[i-1], f"DEMO_SKILL_{i:03d}", f"Demo skill {i:03d}", "Synthetic skill label; not an OULAD code", True) for i in range(1,N+1)])

question_rows = question_rows[:200]
qids=[uid("question",r["source_id"]) for r in question_rows]
qvids=[uid("question-version",r["source_id"]) for r in question_rows]
question_row_by_version={qvids[i]:question_rows[i] for i in range(len(qvids))}
question_skill_by_version={qvids[i]:skills[i%len(skills)] for i in range(len(qvids))}
def option_letter(qvid: str, correct: bool = True) -> str:
    answer=question_row_by_version[qvid]["answer_key"]
    if correct:
        return answer
    return next(letter for letter in "ABCDE" if letter != answer)
insert("question", ["id","bank_id","created_by_user_id","status","visibility","created_at"], [
    (qids[i], Raw(bank_id_expr), learners[i%len(learners)], "DRAFT", "PRIVATE", Raw(now)) for i in range(len(question_rows))])
insert("question_version", ["id","question_id","version_no","stem","explanation","difficulty","status","created_at"], [
    (qvids[i], qids[i], 1, r["stem"], None, ["EASY","MEDIUM","HARD","VERY_EASY","VERY_HARD"][i%5], "APPROVED", Raw(now)) for i,r in enumerate(question_rows)])
option_rows=[]
for i,r in enumerate(question_rows):
    for pos in range(1,6):
        option_rows.append((uid("question-option",f"{r['source_id']}:{pos}"),qvids[i],pos,r[f"option_{pos}"],"ABCDE"[pos-1]==r["answer_key"]))
insert("question_option", ["id","question_version_id","position","body","is_correct"], option_rows)
insert("question_version_skill", ["question_version_id","skill_id","weight"], [
    (qvids[i],question_skill_by_version[qvids[i]],1.0) for i in range(len(question_rows))])
insert("question_version_media", ["question_version_id","media_asset_id","usage_type"], [
    (qvids[i],assets[i],"PROMPT") for i in range(N)])
sql.append("UPDATE question SET status='APPROVED', visibility='PUBLIC' WHERE id IN ("+", ".join(q(qid) for qid in qids)+");")
contributions=[uid("question-contribution",i) for i in range(1,N+1)]
insert("question_contribution", ["id","contributor_user_id","source_type","source_id","requested_visibility","status","reviewer_user_id","decision_reason","submitted_at","decided_at"], [
    (contributions[i-1],learners[i-1],"DIRECT",None,"PUBLIC","APPROVED",admins[(i-1)%len(admins)],"Imported CommonsenseQA sample; approved for demo pool",Raw(past),Raw(now)) for i in range(1,N+1)])
insert("question_contribution_item", ["id","contribution_id","question_id","proposed_stem","proposed_explanation","difficulty","proposed_options","approved_question_version_id"], [
    (uid("contribution-item",i),contributions[i-1],qids[i-1],question_rows[i-1]["stem"],None,["EASY","MEDIUM","HARD","VERY_EASY","VERY_HARD"][(i-1)%5],{"source":"CommonsenseQA","options":[question_rows[i-1][f"option_{p}"] for p in range(1,6)],"answer_key":question_rows[i-1]["answer_key"]},qvids[i-1]) for i in range(1,N+1)])
insert("question_review_event", ["id","contribution_id","reviewer_user_id","decision","reason","occurred_at"], [
    (uid("question-review",i),contributions[i-1],admins[(i-1)%len(admins)],"APPROVED","Synthetic seed moderation event",Raw(now)) for i in range(1,N+1)])
insert("question_contribution_skill", ["contribution_item_id","skill_id"], [
    (uid("contribution-item",i),skills[i-1]) for i in range(1,N+1)])
insert("question_version_tag", ["question_version_id","tag"], [
    (qvids[i],tag) for i in range(len(qvids))
    for tag in ("commonsenseqa",f"seed-topic-{(i%25)+1:02d}")])
insert("question_duplicate_candidate", ["id","contribution_item_id","existing_question_id","existing_question_version_id","similarity_score","matching_tags","matching_keywords","difficulty_matches","decision","reviewed_by_user_id","review_reason","created_at","reviewed_at"], [
    (uid("question-duplicate-candidate",i),uid("contribution-item",i),qids[i%len(qids)],qvids[i%len(qvids)],0.55+((i%40)/100),["commonsenseqa"],["seed","question"],True,"NOT_DUPLICATE",admins[(i-1)%len(admins)],"Reviewed as a distinct question version.",Raw(past),Raw(now))
    for i in range(1,N+1)])
sql.append("UPDATE question_contribution_item SET duplicate_status='NO_MATCH', duplicate_checked_at=now() WHERE id IN ("+", ".join(q(uid("contribution-item",i)) for i in range(1,N+1))+");")

# V003 — Course catalog: 100 organization courses, 100 independent demo courses, plus the 7 OULAD modules.
course_records=[]
for i in range(1,N+1):
    course_records.append((demo_course_id[("org",i)],organizations[i-1],organizers[i-1],f"org-demo-course-{i:03d}","PUBLISHED",Raw(now),Raw(now)))
for i in range(1,N+1):
    course_records.append((demo_course_id[("ind",i)],None,synthetic_learners[i-1],f"ind-demo-course-{i:03d}","PUBLISHED",Raw(now),Raw(now)))
for m in modules:
    course_records.append((module_course_id[m],None,organizers[0],f"oulad-{m.lower()}","PUBLISHED",Raw(now),Raw(now)))
insert("course", ["id","organization_id","created_by_user_id","slug","status","created_at","updated_at"], course_records)

version_records=[]; version_meta=[]
for i in range(1,N+1):
    version_records.append((demo_version_id[("org",i)],demo_course_id[("org",i)],1,"PUBLISHED",f"Organization demo course {i:03d}","Synthetic course seed", "Demo content generated for workflow coverage",assets[(i-1)%N],30,60,100.0,True,9900,"VND",Raw(now),Raw(now)))
    version_meta.append(demo_version_id[("org",i)])
for i in range(1,N+1):
    version_records.append((demo_version_id[("ind",i)],demo_course_id[("ind",i)],1,"PUBLISHED",f"Independent demo course {i:03d}","Synthetic course seed", "Demo content generated for workflow coverage",assets[(i-1)%N],30,None,100.0,False,0,"VND",Raw(now),Raw(now)))
    version_meta.append(demo_version_id[("ind",i)])
presentation_version_numbers: dict[str, int] = defaultdict(int)
for m,p in presentations:
    presentation_version_numbers[m] += 1
    version_records.append((presentation_version_id[(m,p)],module_course_id[m],presentation_version_numbers[m],"PUBLISHED",f"OULAD {m} presentation {p}","Imported anonymized module presentation",f"Source module {m}; presentation {p}; course structure is demo scaffolding",assets[0],None,None,100.0,False,0,"GBP",Raw(now),Raw(now)))
    version_meta.append(presentation_version_id[(m,p)])
if len({(row[1], row[2]) for row in version_records}) != len(version_records):
    raise ValueError("Duplicate (course_id, version_no) in course_version seed")
insert("course_version", ["id","course_id","version_no","status","title","summary","description","cover_media_asset_id","learning_duration_days","certification_deadline_days","completion_min_lesson_percent","certificate_enabled","price_minor","currency","published_at","created_at"], version_records)
insert("course_version_skill", ["course_version_id","skill_id","weight"], [
    (version_id, skills[(index + offset) % N], weight)
    for index, version_id in enumerate(version_meta)
    for offset, weight in ((0, 1.0), (17, 0.65))
])

permission_rows=[]
for i in range(1,N+1):
    permission_rows.append((uid("org-course-permission",i),organizations[i-1],owner_memberships[i-1],demo_course_id[("org",i)],"GRADE_ASSIGNMENTS",organizers[i-1],True,Raw(now),None))
insert("organization_course_permission", ["id","organization_id","membership_id","course_id","permission","granted_by_user_id","active","granted_at","revoked_at"], permission_rows)

# Shared resources: course-version library entries, plus VLE/resource metadata and generic PDF/video items.
resource_rows=[]
for v in version_meta:
    resource_rows.append((resource_for_version[v],organizers[0],"COURSE",f"Course library entry {v[:8]}","Shared library representation of a course version",None,None,v,"PUBLIC","PUBLISHED",None,admins[0],Raw(now),Raw(now),Raw(now)))
for i in range(1,N+1):
    vle=vle_rows[(i-1)%len(vle_rows)]
    resource_rows.append((uid("library-resource",f"oulad-vle:{vle['id_site']}:{i}"),learners[(i-1)%len(learners)],"LINK",f"OULAD VLE {vle['id_site']}",f"Activity {vle['activity_type']}; weeks {vle['week_from']}–{vle['week_to']}",None,f"https://oulad.example.invalid/site/{vle['id_site']}",None,"PUBLIC","PUBLISHED",None,admins[(i-1)%len(admins)],Raw(now),Raw(now),Raw(now)))
for i in range(1,N+1):
    resource_rows.append((uid("library-resource",f"generic:{i}"),learners[(i-1)%len(learners)],"PDF",f"Demo PDF resource {i:03d}","Synthetic attachment metadata; no copyrighted file bytes included",None,None,None,"PRIVATE","PUBLISHED",None,admins[(i-1)%len(admins)],Raw(now),Raw(now),Raw(now)))
insert("library_resource", ["id","created_by_user_id","resource_type","title","description","body","source_url","course_version_id","visibility","status","review_reason","reviewed_by_user_id","reviewed_at","created_at","updated_at"], resource_rows)
vle_resource_ids=[uid("library-resource",f"oulad-vle:{vle_rows[(i-1)%len(vle_rows)]['id_site']}:{i}") for i in range(1,N+1)]
insert("library_resource_media", ["id","library_resource_id","media_asset_id","usage_type","position"], [
    (uid("library-resource-media",i),uid("library-resource",f"generic:{i}"),assets[i-1],"ATTACHMENT",1) for i in range(1,N+1)])
insert("organization_brand", ["organization_id","logo_media_asset_id","cover_media_asset_id","updated_at"], [
    (organizations[i-1],assets[(i-1)%N],assets[i%N],Raw(now)) for i in range(1,N+1)])
insert("organization_revision_evidence", ["id","revision_id","media_asset_id","evidence_type","created_at"], [
    (uid("organization-evidence",i),revisions[i-1],assets[i-1],"REGISTRATION_DOCUMENT",Raw(now)) for i in range(1,N+1)])
sql.append("UPDATE user_account SET avatar_media_asset_id=media.id FROM media_asset media WHERE user_account.id IN ("+", ".join(q(u) for u in learners[:N])+ ") AND media.id=(SELECT id FROM media_asset ORDER BY id LIMIT 1);")

# Course structure. Every lesson gets a library resource; quiz and assignment are additional content types.
module_rows=[]; lesson_rows=[]; lesson_resource_rows=[]
for ix,v in enumerate(version_meta,1):
    mid=module_id[v]; lid=lesson_id[v]
    module_rows.append((mid,v,1,f"Module 1 — {ix:03d}","Seed module"))
    lesson_rows.append((lid,mid,1,f"Lesson 1 — {ix:03d}","Seed lesson with a shared library resource",True))
    lesson_resource_rows.append((uid("lesson-resource",v),lid,resource_for_version[v],1,True,None))
insert("course_module", ["id","course_version_id","position","title","description"], module_rows)
insert("course_lesson", ["id","module_id","position","title","body","required_for_completion"], lesson_rows)
insert("course_lesson_resource", ["id","lesson_id","library_resource_id","position","required_for_completion","resource_label"], lesson_resource_rows)

quiz_rows=[]; quiz_link_rows=[]
for i in range(1,N+1):
    quiz_id=uid("lesson-quiz",i); quiz_rows.append((quiz_id,lesson_id[demo_version_id[("org",i)]],f"Practice quiz {i:03d}",70.0,3))
    for j in range(1,4): quiz_link_rows.append((quiz_id,qvids[(i*3+j-4)%len(qvids)],j,1.0))
insert("lesson_quiz", ["id","lesson_id","title","pass_percent","max_attempts"], quiz_rows)
insert("lesson_quiz_question", ["lesson_quiz_id","question_version_id","position","points"], quiz_link_rows)

assignment_rows=[]; rubric_rows=[]
assignment_ids={}; rubric_ids={}
for i in range(1,N+1):
    for slot in (1,2):
        key=(i,slot)
        aid=uid("assignment",i) if slot==1 else uid("assignment",f"secondary:{i}")
        rubric_id=uid("rubric",i) if slot==1 else uid("rubric",f"secondary:{i}")
        assignment_ids[key]=aid; rubric_ids[key]=rubric_id
        assignment_rows.append((aid,lesson_id[demo_version_id[("org",i)]],demo_version_id[("org",i)],f"Written assignment {i:03d}-{slot}","Submit a short written response and supporting evidence.",14,3,60.0,True))
        rubric_rows.append((rubric_id,aid,1,"Completeness and reasoning",100.0))
insert("assignment", ["id","lesson_id","course_version_id","title","instructions","due_after_days","max_submissions","pass_percent","allow_resubmission"], assignment_rows)
insert("assignment_rubric_criterion", ["id","assignment_id","position","criterion","max_points"], rubric_rows)

assessment_rows=[]; assessment_question_rows=[]; assessment_assignment_rows=[]
for i in range(1,N+1):
    aid=uid("assessment",i); assessment_rows.append((aid,demo_version_id[("org",i)],f"Final assessment {i:03d}",70.0,3,"PUBLISHED",100.0))
    if i % 2 == 1:
        for j in range(1,4): assessment_question_rows.append((aid,qvids[(i*3+j-4)%len(qvids)],j,1.0))
    else:
        for slot in (1,2): assessment_assignment_rows.append((aid,assignment_ids[(i,slot)],slot))
quiz_assessment_ids={row[0] for row in assessment_question_rows}
written_assessment_ids={row[0] for row in assessment_assignment_rows}
all_assessment_ids={row[0] for row in assessment_rows}
if quiz_assessment_ids & written_assessment_ids or quiz_assessment_ids | written_assessment_ids != all_assessment_ids:
    raise ValueError("Each published assessment must have exactly one seeded mode")
insert("assessment", ["id","course_version_id","title","pass_percent","max_attempts","status","requires_lesson_percent"], assessment_rows)
insert("assessment_question", ["assessment_id","question_version_id","position","points"], assessment_question_rows)
insert("assessment_assignment", ["assessment_id","assignment_id","position"], assessment_assignment_rows)

# OULAD registration sample maps to its actual module/presentation rows. No student identity is exposed.
reg_rows=[]; used_student_course=set(); reg_enrollment_map={}
reg_candidates=[]
for r in registration_rows:
    key=(r["id_student"],r["code_module"])
    pair=(r["code_module"],r["code_presentation"])
    if key in used_student_course or r["id_student"] not in student_id or pair not in presentation_version_id: continue
    used_student_course.add(key)
    reg_candidates.append(r)
    if len(reg_candidates)>=150: break
oulad_enrollment_ids=[]
for i,r in enumerate(reg_candidates,1):
    pair=(r["code_module"],r["code_presentation"]); eid=uid("enrollment",f"oulad:{r['id_student']}:{r['code_module']}")
    eid_course=module_course_id[r["code_module"]]; ver=presentation_version_id[pair]
    reg_enrollment_map[(r["id_student"],r["code_module"],r["code_presentation"])]=eid
    # Historical course dates are deliberately shifted to a fixed demo window, preserving relative registration offset only.
    offset=int(float(r["date_registration"] or 0)); days=max(-60,min(60,offset))
    enrolled=f"2014-01-01 00:00:00+00:00" if days==0 else f"2014-01-01 00:00:00+00:00"
    reg_rows.append((eid,student_id[r["id_student"]],eid_course,ver,"ACTIVE",Raw("TIMESTAMPTZ '2014-01-01 00:00:00+00:00' + make_interval(days=>%d)"%days),None,None,None,None,None))
    oulad_enrollment_ids.append(eid)

demo_enrollments=[]
for i in range(1,N+1):
    demo_enrollments.append((uid("enrollment",f"demo:{i}"),synthetic_learners[i-1],demo_course_id[("org",i)],demo_version_id[("org",i)],"ACTIVE",Raw("now() - interval '3 days'"),None,None,None,None,None))
insert("enrollment", ["id","learner_id","course_id","course_version_id","status","enrolled_at","learning_deadline_at","certification_deadline_at","completed_at","closed_at","close_reason"], reg_rows+demo_enrollments)

# V019 — Learner course engagement and measurable learning goals.
insert("course_bookmark", ["learner_id","course_id","created_at"], [
    (synthetic_learners[i-1],demo_course_id[("org",i)],Raw(now)) for i in range(1,N+1)])
course_review_ids=[uid("course-review",i) for i in range(1,N+1)]
insert("course_review", ["id","course_id","learner_id","enrollment_id","rating","body","moderation_status","created_at","updated_at"], [
    (course_review_ids[i-1],demo_course_id[("org",i)],synthetic_learners[i-1],uid("enrollment",f"demo:{i}"),3+(i%3),f"Seed learner review for course {i:03d}.","VISIBLE",Raw(now),Raw(now)) for i in range(1,N+1)])
course_comment_ids=[uid("course-comment",f"root:{i}") for i in range(1,N+1)]
course_reply_ids=[uid("course-comment",f"reply:{i}") for i in range(1,N+1)]
insert("course_comment", ["id","course_id","author_user_id","parent_comment_id","body","moderation_status","created_at","updated_at"], [
    (course_comment_ids[i-1],demo_course_id[("org",i)],synthetic_learners[i-1],None,f"Seed course discussion thread {i:03d}.","VISIBLE",Raw(now),Raw(now)) for i in range(1,N+1)] + [
    (course_reply_ids[i-1],demo_course_id[("org",i)],organizers[i-1],course_comment_ids[i-1],f"Organizer reply to discussion thread {i:03d}.","VISIBLE",Raw(now),Raw(now)) for i in range(1,N+1)])
feedback_report_rows=[]
for i in range(1,N+1):
    target=i%3
    feedback_report_rows.append((
        uid("course-feedback-report",i),demo_course_id[("org",i)],synthetic_learners[i-1],
        ("COURSE","REVIEW","COMMENT")[target],
        course_review_ids[i-1] if target==1 else None,
        course_reply_ids[i-1] if target==2 else None,
        "SEED_REVIEW","Synthetic moderation example","RESOLVED",admins[(i-1)%len(admins)],
        "Reviewed synthetic course feedback report.",Raw(past),Raw(now)))
insert("course_feedback_report", ["id","course_id","reporter_user_id","target_type","review_id","comment_id","reason_code","details","status","reviewed_by_user_id","decision_reason","created_at","decided_at"], feedback_report_rows)
insert("learner_learning_goal", ["id","user_id","skill_id","title","current_proficiency","target_proficiency","target_date","weekly_goal_minutes","is_primary","status","created_at","updated_at"], [
    (uid("learner-learning-goal",i),synthetic_learners[i-1],skills[i-1],f"Improve demo skill {i:03d}",20.0,70.0,Raw("CURRENT_DATE + 30"),180,True,"ACTIVE",Raw(now),Raw(now)) for i in range(1,N+1)])
assistant_conversation_ids=[uid("assistant-conversation",i) for i in range(1,N+1)]
insert("assistant_conversation", ["id","user_id","title","status","created_at","updated_at"], [
    (assistant_conversation_ids[i-1],synthetic_learners[i-1],f"Learning plan conversation {i:03d}","ACTIVE",Raw(now),Raw(now)) for i in range(1,N+1)])
insert("assistant_message", ["id","conversation_id","sequence_no","role","content","model_version","source_snapshot","created_at"], [
    (uid("assistant-message",f"{i}:1"),assistant_conversation_ids[i-1],1,"USER",f"Help me plan practice for demo skill {i:03d}.",None,[],Raw(now)) for i in range(1,N+1)] + [
    (uid("assistant-message",f"{i}:2"),assistant_conversation_ids[i-1],2,"ASSISTANT",f"Start with the linked course and practice set for demo skill {i:03d}.","local-rag-seed",[{"source":"public-platform-knowledge","demo_only":True}],Raw(now)) for i in range(1,N+1)])

insert("lesson_progress", ["enrollment_id","lesson_id","status","started_at","completed_at"], [
    (uid("enrollment",f"demo:{i}"),lesson_id[demo_version_id[("org",i)]],"COMPLETED",Raw("now() - interval '2 days'"),Raw("now() - interval '1 day'")) for i in range(1,N+1)])

submission_rows=[]; submission_media_rows=[]; criterion_grade_rows=[]
for i in range(1,N+1):
    context="FINAL_ASSESSMENT" if i % 2 == 0 else "LESSON"
    for slot in (1,2):
        sid=uid("assignment-submission",i) if slot==1 else uid("assignment-submission",f"secondary:{i}")
        submission_rows.append((sid,assignment_ids[(i,slot)],uid("enrollment",f"demo:{i}"),1,context,"GRADED",f"Seed written response {i:03d}-{slot}",Raw("now() - interval '1 day'"),organizers[i-1],75.0,True,"Meets the demo rubric.",Raw(now),Raw(now)))
        submission_media_rows.append((sid,assets[(i+slot-2)%N],1))
        criterion_grade_rows.append((sid,rubric_ids[(i,slot)],75.0,"Demo rubric score"))
insert("assignment_submission", ["id","assignment_id","enrollment_id","attempt_no","context","status","answer_text","submitted_at","graded_by_user_id","score_percent","passed","feedback","graded_at","created_at"], submission_rows)
insert("assignment_submission_media", ["submission_id","media_asset_id","position"], submission_media_rows)
insert("submission_criterion_grade", ["submission_id","criterion_id","score","feedback"], criterion_grade_rows)
insert("assignment_grade_event", ["id","submission_id","revision_no","grader_user_id","score_percent","passed","feedback","rubric_snapshot","created_at"], [
    (uid("assignment-grade-event", i), uid("assignment-submission", i), 1, organizers[i-1], 75.0, True,
     "Initial demo grading decision", [{"criterionId": uid("rubric", i), "score": 75.0, "feedback": "Demo rubric score"}], Raw(now))
    for i in range(1, N+1)
])
insert("assignment_regrade_request", ["id","submission_id","requested_by_user_id","reason","status","reviewed_by_user_id","review_reason","requested_at","reviewed_at"], [
    (uid("assignment-regrade-request", i), uid("assignment-submission", i), synthetic_learners[i-1],
     f"Please review the demo grading decision {i:03d}.",
     "PENDING" if i % 2 == 1 else ("APPROVED" if i % 4 == 0 else "REJECTED"),
     None if i % 2 == 1 else admins[(i-1) % len(admins)],
     None if i % 2 == 1 else "Demo regrade decision recorded",
     Raw(now), None if i % 2 == 1 else Raw(now))
    for i in range(1, N+1)
])

assessment_attempt_rows=[]; aa_question_rows=[]; aa_submission_rows=[]
for i in range(1,N+1):
    aa=uid("assessment-attempt",i); aid=uid("assessment",i); eid=uid("enrollment",f"demo:{i}")
    assessment_attempt_rows.append((aa,aid,eid,1,"PASSED",80.0,Raw("now() - interval '12 hours'"),Raw("now() - interval '11 hours'"),Raw("now() - interval '11 hours'")))
    if i % 2 == 1:
        for j in range(1,4):
            qv=qvids[(i*3+j-4)%len(qvids)]
            aa_question_rows.append((aa,qv,{"selected":option_letter(qv)},True,1.0))
    else:
        for slot in (1,2):
            sid=uid("assignment-submission",i) if slot==1 else uid("assignment-submission",f"secondary:{i}")
            aa_submission_rows.append((aa,assignment_ids[(i,slot)],sid))
insert("assessment_attempt", ["id","assessment_id","enrollment_id","attempt_no","status","score_percent","started_at","submitted_at","completed_at"], assessment_attempt_rows)
insert("assessment_attempt_question", ["attempt_id","question_version_id","answer_snapshot","is_correct","points_awarded"], aa_question_rows)
insert("assessment_attempt_submission", ["assessment_attempt_id","assignment_id","assignment_submission_id"], aa_submission_rows)

lesson_quiz_attempt_rows=[]; lesson_quiz_answer_rows=[]
for i in range(1,N+1):
    at=uid("lesson-quiz-attempt",i); lqid=uid("lesson-quiz",i)
    lesson_quiz_attempt_rows.append((at,lqid,uid("enrollment",f"demo:{i}"),1,"PASSED",90.0,Raw("now() - interval '2 days'"),Raw("now() - interval '2 days'")))
    qv=qvids[(i*3-3)%len(qvids)]
    lesson_quiz_answer_rows.append((at,qv,{"selected":option_letter(qv)},True,1.0))
insert("lesson_quiz_attempt", ["id","lesson_quiz_id","enrollment_id","attempt_no","status","score_percent","started_at","submitted_at"], lesson_quiz_attempt_rows)
insert("lesson_quiz_attempt_answer", ["attempt_id","question_version_id","answer_snapshot","is_correct","points_awarded"], lesson_quiz_answer_rows)
sql.append("UPDATE enrollment SET status='COMPLETED', completed_at=now() - interval '1 day' WHERE id IN ("+", ".join(q(uid("enrollment",f"demo:{i}")) for i in range(1,N+1))+");")
insert("completion_evaluation", ["id","enrollment_id","status","evaluated_by_user_id","evidence_snapshot","evaluated_at"], [
    (uid("completion-evaluation",i),uid("enrollment",f"demo:{i}"),"COMPLETED",organizers[i-1],{"lesson_percent":100,"assessment_attempt":uid("assessment-attempt",i)},Raw(now)) for i in range(1,N+1)])

# V005 — Commerce/access. These records are deliberately marked as MANUAL demo settlements.
all_course_versions = list(dict.fromkeys(version_meta))
insert("course_sale_policy", ["course_version_id","access_mode","learning_price_minor","certificate_price_minor","enrollment_open_at","enrollment_close_at","active"], [
    (v,"PUBLIC",9900,2500 if v in {demo_version_id[("org",i)] for i in range(1,N+1)} else 0,None,None,True) for v in all_course_versions])
insert("voucher", ["id","code","discount_type","discount_value","max_redemptions","starts_at","ends_at","active","created_by_user_id"], [
    (uid("voucher",i),f"SEED-{i:04d}","PERCENT",10+(i%40),100,Raw(past),Raw(future),True,admins[i%len(admins)]) for i in range(1,N+1)])
payment_ids=[uid("payment-order",i) for i in range(1,N+1)]
payment_tx_ids=[uid("payment-transaction",i) for i in range(1,N+1)]
insert("payment_order", ["id","learner_id","course_version_id","order_type","amount_minor","currency","status","idempotency_key","created_at","expires_at","paid_at","community_content_id"], [
    (payment_ids[i-1],synthetic_learners[i-1],demo_version_id[("org",i)],"COURSE_ACCESS",9900,"VND","PAID",f"seed-order-{i:04d}",Raw(past),Raw(future),Raw(now),None) for i in range(1,N+1)])
insert("payment_transaction", ["id","payment_order_id","provider","provider_transaction_id","status","request_payload","response_payload","signature_valid","created_at","settled_at"], [
    (payment_tx_ids[i-1],payment_ids[i-1],"MANUAL",f"seed-manual-tx-{i:04d}","SUCCEEDED",{"demo":True,"provider":"manual"},{"settled":True,"demo_only":True},True,Raw(past),Raw(now)) for i in range(1,N+1)])
insert("payment_callback_event", ["id","provider","provider_event_id","payment_transaction_id","signature_valid","payload","received_at","processed_at","processing_status"], [
    (uid("payment-callback",i),"MANUAL",f"seed-manual-event-{i:04d}",payment_tx_ids[i-1],True,{"demo":True,"outcome":"paid"},Raw(now),Raw(now),"PROCESSED") for i in range(1,N+1)])
insert("voucher_redemption", ["id","voucher_id","learner_id","payment_order_id","redeemed_at","discount_minor"], [
    (uid("voucher-redemption",i),uid("voucher",i),synthetic_learners[i-1],payment_ids[i-1],Raw(now),1000) for i in range(1,N+1)])
certificate_payment_ids=[uid("payment-order",f"certificate:{i}") for i in range(1,N+1)]
certificate_payment_tx_ids=[uid("payment-transaction",f"certificate:{i}") for i in range(1,N+1)]
insert("payment_order", ["id","learner_id","course_version_id","order_type","amount_minor","currency","status","idempotency_key","created_at","expires_at","paid_at","community_content_id"], [
    (certificate_payment_ids[i-1],synthetic_learners[i-1],demo_version_id[("org",i)],"CERTIFICATE_FEE",2500,"VND","PAID",f"seed-cert-order-{i:04d}",Raw(past),Raw(future),Raw(now),None) for i in range(1,N+1)])
insert("payment_transaction", ["id","payment_order_id","provider","provider_transaction_id","status","request_payload","response_payload","signature_valid","created_at","settled_at"], [
    (certificate_payment_tx_ids[i-1],certificate_payment_ids[i-1],"MANUAL",f"seed-cert-manual-tx-{i:04d}","SUCCEEDED",{"demo":True,"product":"certificate_fee"},{"settled":True,"demo_only":True},True,Raw(past),Raw(now)) for i in range(1,N+1)])
insert("payment_callback_event", ["id","provider","provider_event_id","payment_transaction_id","signature_valid","payload","received_at","processed_at","processing_status"], [
    (uid("payment-callback",f"certificate:{i}"),"MANUAL",f"seed-cert-manual-event-{i:04d}",certificate_payment_tx_ids[i-1],True,{"demo":True,"outcome":"paid","product":"certificate_fee"},Raw(now),Raw(now),"PROCESSED") for i in range(1,N+1)])
insert("voucher_redemption", ["id","voucher_id","learner_id","payment_order_id","redeemed_at","discount_minor"], [
    (uid("voucher-redemption",f"certificate:{i}"),uid("voucher",i),synthetic_learners[i-1],certificate_payment_ids[i-1],Raw(now),250) for i in range(1,N+1)])
insert("access_request", ["id","learner_id","course_version_id","status","decided_by_user_id","reason","created_at","decided_at"], [
    (uid("access-request",i),learners[i-1],all_course_versions[(i-1)%len(all_course_versions)],"APPROVED",admins[i%len(admins)],"Approved demo access request",Raw(past),Raw(now)) for i in range(1,N+1)])
insert("learner_access_invitation", ["id","invited_by_user_id","invitee_email","course_version_id","library_resource_id","status","token_hash","expires_at","accepted_by_user_id","created_at","community_content_id"], [
    (uid("learner-access-invitation",i),organizers[(i-1)%N],f"learner{i:03d}@seed.skillproof.invalid",all_course_versions[(i-1)%len(all_course_versions)],None,"ACCEPTED",hashlib.sha512(f"access-invite:{i}".encode()).hexdigest(),Raw(future),synthetic_learners[i-1],Raw(past),None) for i in range(1,N+1)])

# V006 — Issuer approval, certificate eligibility and local-only chain queue records.
issuer_apps=[uid("issuer-application",i) for i in range(1,N+1)]
wallets=[uid("issuer-wallet",i) for i in range(1,N+1)]
programs=[uid("certification-program",i) for i in range(1,N+1)]
eligibilities=[uid("certificate-eligibility",i) for i in range(1,N+1)]
certificates=[uid("certificate",i) for i in range(1,N+1)]
chain_ops=[uid("certificate-chain-operation",i) for i in range(1,N+1)]
insert("issuer_application", ["id","organization_id","submitted_by_user_id","status","decision_reason","reviewed_by_user_id","submitted_at","decided_at"], [
    (issuer_apps[i-1],organizations[i-1],organizers[i-1],"APPROVED","Demo issuer approval; no real chain verification",admins[i%len(admins)],Raw(past),Raw(now)) for i in range(1,N+1)])
insert("issuer_application_evidence", ["id","application_id","media_asset_id","evidence_type"], [
    (uid("issuer-evidence",i),issuer_apps[i-1],assets[i-1],"DEMO_ORGANIZATION_EVIDENCE") for i in range(1,N+1)])
insert("issuer_application_course_version", ["application_id","course_version_id"], [
    (issuer_apps[i-1],demo_version_id[("org",i)]) for i in range(1,N+1)])
insert("issuer_wallet", ["id","application_id","chain_id","wallet_address","status","challenge_hash","challenge_expires_at","verified_at"], [
    (wallets[i-1],issuer_apps[i-1],"LOCAL_DEMO",f"0x{i:040x}","VERIFIED",hashlib.sha512(f"wallet-challenge:{i}".encode()).hexdigest(),Raw(future),Raw(now)) for i in range(1,N+1)])
insert("certification_program", ["id","organization_id","course_version_id","author_user_id","issuer_application_id","status","credential_template","policy_hash","requested_at","reviewed_by_user_id","decision_reason","approved_at"], [
    (programs[i-1],organizations[i-1],demo_version_id[("org",i)],organizers[i-1],issuer_apps[i-1],"APPROVED",{"name":f"Demo certificate {i:03d}","demo_only":True},hashlib.sha256(f"policy:{i}".encode()).hexdigest(),Raw(past),admins[i%len(admins)],"Approved synthetic demo program",Raw(now)) for i in range(1,N+1)])
insert("certificate_eligibility", ["id","certification_program_id","enrollment_id","assessment_attempt_id","status","evaluated_at","reason"], [
    (eligibilities[i-1],programs[i-1],uid("enrollment",f"demo:{i}"),uid("assessment-attempt",i),"ISSUED",Raw(now),"Demo enrollment completed within both deadline windows and passed final assessment") for i in range(1,N+1)])
insert("certificate", ["id","certification_program_id","learner_id","enrollment_id","credential_id","status","issued_at","revoked_at","revoke_reason","credential_hash","metadata_uri"], [
    (certificates[i-1],programs[i-1],synthetic_learners[i-1],uid("enrollment",f"demo:{i}"),f"demo-credential-{i:05d}","ISSUED",Raw(now),None,None,hashlib.sha256(f"credential:{i}".encode()).hexdigest(),f"https://metadata.example.invalid/demo/{i}") for i in range(1,N+1)])
insert("certificate_chain_operation", ["id","certificate_id","issuer_wallet_id","initiated_by_user_id","operation_type","status","chain_id","contract_address","transaction_hash","token_id","attempts","last_error","created_at","submitted_at","confirmed_at"], [
    (chain_ops[i-1],certificates[i-1],wallets[i-1],organizers[i-1],"ISSUE","QUEUED","LOCAL_DEMO",None,None,None,0,"Seed only: no blockchain transaction was submitted",Raw(now),None,None) for i in range(1,N+1)])
insert("certificate_provenance", ["id","certificate_id","chain_operation_id","credential_hash","chain_id","contract_address","token_id","metadata_uri","anchored_at"], [
    (uid("certificate-provenance",i),certificates[i-1],chain_ops[i-1],hashlib.sha256(f"credential:{i}".encode()).hexdigest(),"LOCAL_DEMO",None,None,f"https://metadata.example.invalid/demo/{i}",None) for i in range(1,N+1)])

# V007 — Community practice content, revisions, attempts and moderated interactions.
community_ids=[uid("community-content",i) for i in range(1,N+1)]
community_revisions=[uid("community-revision",i) for i in range(1,N+1)]
community_attempts=[uid("community-attempt",i) for i in range(1,N+1)]
community_reviews=[uid("community-review",i) for i in range(1,N+1)]
insert("community_content", ["id","author_user_id","linked_library_resource_id","content_type","title","visibility","status","access_price_minor","created_at","updated_at","published_at"], [
    (community_ids[i-1],learners[i-1],None,"QUIZ",f"Community practice set {i:03d}","PAID" if i%2==0 else "PUBLIC","PUBLISHED",2500 if i%2==0 else 0,Raw(past),Raw(now),Raw(now)) for i in range(1,N+1)])
community_payment_ids=[uid("payment-order",f"community:{i}") for i in range(1,N+1)]
community_payment_tx_ids=[uid("payment-transaction",f"community:{i}") for i in range(1,N+1)]
insert("payment_order", ["id","learner_id","course_version_id","order_type","amount_minor","currency","status","idempotency_key","created_at","expires_at","paid_at","community_content_id"], [
    (community_payment_ids[i-1],synthetic_learners[i-1],None,"COMMUNITY_ACCESS",2500,"VND","PAID",f"seed-community-order-{i:04d}",Raw(past),Raw(future),Raw(now),community_ids[(i*2-1)%N]) for i in range(1,N+1)])
insert("payment_transaction", ["id","payment_order_id","provider","provider_transaction_id","status","request_payload","response_payload","signature_valid","created_at","settled_at"], [
    (community_payment_tx_ids[i-1],community_payment_ids[i-1],"MANUAL",f"seed-community-manual-tx-{i:04d}","SUCCEEDED",{"demo":True,"product":"community_access"},{"settled":True,"demo_only":True},True,Raw(past),Raw(now)) for i in range(1,N+1)])
insert("payment_callback_event", ["id","provider","provider_event_id","payment_transaction_id","signature_valid","payload","received_at","processed_at","processing_status"], [
    (uid("payment-callback",f"community:{i}"),"MANUAL",f"seed-community-manual-event-{i:04d}",community_payment_tx_ids[i-1],True,{"demo":True,"outcome":"paid","product":"community_access"},Raw(now),Raw(now),"PROCESSED") for i in range(1,N+1)])
insert("voucher_redemption", ["id","voucher_id","learner_id","payment_order_id","redeemed_at","discount_minor"], [
    (uid("voucher-redemption",f"community:{i}"),uid("voucher",i),synthetic_learners[i-1],community_payment_ids[i-1],Raw(now),250) for i in range(1,N+1)])
insert("community_content_revision", ["id","content_id","revision_no","editor_user_id","body","status","created_at"], [
    (community_revisions[i-1],community_ids[i-1],1,learners[i-1],f"Seed practice content {i:03d} based on a licensed CommonsenseQA sample.","APPROVED",Raw(now)) for i in range(1,N+1)])
insert("community_revision_question", ["revision_id","question_version_id","position","points"], [
    (community_revisions[i-1],qvids[(i*3+j-4)%len(qvids)],j,1.0) for i in range(1,N+1) for j in range(1,4)])
insert("community_attempt", ["id","content_id","revision_id","learner_id","status","score_percent","started_at","submitted_at"], [
    (community_attempts[i-1],community_ids[i-1],community_revisions[i-1],synthetic_learners[i-1],"GRADED",80.0,Raw(past),Raw(now)) for i in range(1,N+1)])
insert("community_attempt_answer", ["attempt_id","question_version_id","answer_snapshot","is_correct","answered_at"], [
    (community_attempts[i-1],qvids[(i*3-3)%len(qvids)],{"selected":option_letter(qvids[(i*3-3)%len(qvids)])},True,Raw(now)) for i in range(1,N+1)])
insert("community_content_media", ["content_id","media_asset_id","usage_type","position"], [
    (community_ids[i-1],assets[i-1],"COVER",1) for i in range(1,N+1)])
insert("community_review", ["id","content_id","reviewer_user_id","rating","body","status","created_at"], [
    (community_reviews[i-1],community_ids[i-1],synthetic_learners[i-1],4+(i%2),"Useful demo review.","VISIBLE",Raw(now)) for i in range(1,N+1)])
insert("community_comment", ["id","content_id","author_user_id","parent_comment_id","body","status","created_at"], [
    (uid("community-comment",i),community_ids[i-1],synthetic_learners[i-1],None,f"Demo discussion comment {i:03d}","VISIBLE",Raw(now)) for i in range(1,N+1)])
insert("community_report", ["id","content_id","review_id","reporter_user_id","moderator_user_id","reason_code","status","resolution","created_at","resolved_at"], [
    (uid("community-report",i),community_ids[i-1] if i%2 else None,community_reviews[i-1] if i%2==0 else None,learners[(i+N//2-1)%len(learners)],admins[i%len(admins)],"SEED_REVIEW","RESOLVED","Resolved synthetic moderation case",Raw(past),Raw(now)) for i in range(1,N+1)])
insert("community_access_request", ["id","content_id","learner_id","status","reviewer_user_id","reason","requested_at","decided_at"], [
    (uid("community-access-request",i),community_ids[i-1],synthetic_learners[(i-1)%N],"APPROVED",admins[i%len(admins)],"Demo access request",Raw(past),Raw(now)) for i in range(1,N+1)])

# V008 — Battle history, public-pool questions, rating events and monthly motivation.
battles=[uid("battle",i) for i in range(1,N+1)]
battle_question_versions=[qvids[(i-1)%len(qvids)] for i in range(1,N+1)]
def battle_skill_from_question_version(qv: str) -> Raw:
    # Read the skill from the inserted database relation itself. This keeps the
    # deferred V021 guard authoritative even if existing seed rows are present.
    return Raw(f"(SELECT skill_id FROM question_version_skill WHERE question_version_id = {q(qv)} ORDER BY skill_id LIMIT 1)")

def battle_skill_from_battle(battle_id: str) -> Raw:
    return Raw(f"(SELECT skill_id FROM battle WHERE id = {q(battle_id)})")

insert("battle", ["id","mode","status","skill_id","started_at","ended_at","created_at"], [
    (battles[i-1],"RANKED","COMPLETED",battle_skill_from_question_version(battle_question_versions[i-1]),Raw(past),Raw(now),Raw(past)) for i in range(1,N+1)])
insert("battle_matchmaking_entry", ["id","user_id","skill_id","battle_id","status","rating_at_queue","queued_at","matched_at"], [
    (uid("battle-match-entry",f"{i}:{side}"),synthetic_learners[(i+side-2)%N],battle_skill_from_battle(battles[i-1]),battles[i-1],"MATCHED",1000+(i%400),Raw(past),Raw(now)) for i in range(1,N+1) for side in (1,2)])
insert("battle_participant", ["battle_id","user_id","final_score","outcome","joined_at"], [
    (battles[i-1],synthetic_learners[(i+side-2)%N],3.0 if side==1 else 2.0,"WIN" if side==1 else "LOSS",Raw(past)) for i in range(1,N+1) for side in (1,2)])
battle_question_ids=[uid("battle-question",i) for i in range(1,N+1)]
insert("battle_question", ["id","battle_id","question_version_id","position","points"], [
    (battle_question_ids[i-1],battles[i-1],battle_question_versions[i-1],1,1.0) for i in range(1,N+1)])
insert("battle_answer", ["id","battle_question_id","user_id","answer_snapshot","is_correct","response_ms","submitted_at"], [
    (uid("battle-answer",f"{i}:{side}"),battle_question_ids[i-1],synthetic_learners[(i+side-2)%N],{"selected":option_letter(battle_question_versions[i-1],side==1)},side==1,15000+100*side,Raw(now)) for i in range(1,N+1) for side in (1,2)])
insert("player_rating_event", ["id","user_id","battle_id","rating_before","rating_after","rating_delta","calculated_at","skill_id"], [
    (uid("player-rating",f"{i}:{side}"),synthetic_learners[(i+side-2)%N],battles[i-1],1000.0,1016.0 if side==1 else 984.0,16.0 if side==1 else -16.0,Raw(now),battle_skill_from_battle(battles[i-1])) for i in range(1,N+1) for side in (1,2)])
insert("player_skill_rating", ["user_id","skill_id","rating","games_played","wins","updated_at"], [
    (synthetic_learners[(i+side-2)%N],battle_skill_from_battle(battles[i-1]),1016.0 if side==1 else 984.0,1,1 if side==1 else 0,Raw(now))
    for i in range(1,N+1) for side in (1,2)])
period_ids=[]
for i in range(1,N+1):
    month_index=2020*12+(i-1)
    year=month_index//12; month=month_index%12+1
    import calendar
    first=f"{year:04d}-{month:02d}-01"
    last=f"{year:04d}-{month:02d}-{calendar.monthrange(year,month)[1]:02d}"
    period_ids.append(uid("motivation-period",i))
    insert("motivation_period", ["id","period_key","starts_on","ends_on","status"], [(period_ids[-1],f"{year:04d}-{month:02d}",first,last,"CLOSED")])
insert("motivation_event", ["id","user_id","period_id","event_type","points_delta","source_type","source_id","occurred_at"], [
    (uid("motivation-event",i),synthetic_learners[i-1],period_ids[i-1],"BATTLE_WIN",10,"BATTLE",battles[i-1],Raw(now)) for i in range(1,N+1)])
insert("leaderboard_snapshot", ["period_id","user_id","rank_no","points_total","computed_at"], [
    (period_ids[i-1],synthetic_learners[i-1],1,10,Raw(now)) for i in range(1,N+1)])

# V009 — Privacy, talent discovery, consent and learning activity. OULAD VLE rows are retained
# as anonymized source observations in event payloads; they are not relabelled as SkillProof grades.
talent_profiles=[uid("talent-profile",i) for i in range(1,N+1)]
insert("talent_profile", ["id","user_id","visibility","summary","updated_at"], [
    (talent_profiles[i-1],synthetic_learners[i-1],["PRIVATE","DISCOVERABLE","PUBLIC"][i%3],f"Synthetic learner profile {i:03d}",Raw(now)) for i in range(1,N+1)])
insert("talent_privacy_setting", ["user_id","show_courses","show_skills","show_certificates","show_battle","allow_organization_contact","updated_at"], [
    (synthetic_learners[i-1],i%2==0,i%2==0,i%3==0,i%2==0,i%4==0,Raw(now)) for i in range(1,N+1)])
insert("talent_skill", ["profile_id","skill_id","proficiency"], [
    (talent_profiles[i-1],skills[(i-1)%N],["BEGINNER","INTERMEDIATE","ADVANCED"][i%3]) for i in range(1,N+1)])
insert("talent_experience", ["id","profile_id","title","organization_name","started_on","ended_on","description"], [
    (uid("talent-experience",i),talent_profiles[i-1],f"Demo experience {i:03d}",f"Demo employer {i:03d}","2021-01-01","2023-01-01","Synthetic profile data") for i in range(1,N+1)])
insert("talent_education", ["id","profile_id","institution","qualification","started_on","ended_on"], [
    (uid("talent-education",i),talent_profiles[i-1],f"Demo institution {i:03d}","Online learning", "2019-01-01","2022-01-01") for i in range(1,N+1)])
insert("organization_learner_connection", ["id","organization_id","learner_user_id","requested_by_user_id","status","message","created_at","decided_at"], [
    (uid("organization-learner-connection",i),organizations[i-1],synthetic_learners[i-1],organizers[i-1],["PENDING","ACCEPTED","DECLINED","REVOKED"][i%4],"Synthetic discovery connection request",Raw(past),Raw(now)) for i in range(1,N+1)])
insert("research_consent", ["id","user_id","purpose","consent_version","granted","recorded_at","withdrawn_at"], [
    (uid("research-consent",i),synthetic_learners[i-1],"AGGREGATED_PRODUCT_RESEARCH","v1",i%3!=0,Raw(past),Raw(now) if i%3==0 else None) for i in range(1,N+1)])
insert("research_data_request", ["id","requester_user_id","reviewer_user_id","request_type","requested_purpose","status","reason","submitted_at","decided_at"], [
    (uid("research-data-request",i),synthetic_learners[i-1],admins[i%len(admins)],request_type,
     "AGGREGATED_PRODUCT_RESEARCH" if request_type == "RESEARCH_ACCESS" else None,
     ["PENDING","APPROVED","REJECTED","COMPLETED"][i%4],"Synthetic privacy request",Raw(past),Raw(now))
    for i in range(1,N+1)
    for request_type in [["EXPORT","DELETE","RESEARCH_ACCESS"][i%3]]])

# Map a sample of OULAD registrations and VLE interactions onto synthetic historical sessions.
matched_activity=[]
for event_no, ar in enumerate(activity_rows,1):
    key=(ar["id_student"],ar["code_module"],ar["code_presentation"])
    if key in reg_enrollment_map:
        matched_activity.append((event_no,ar,reg_enrollment_map[key]))
    if len(matched_activity)>=200: break
sessions=[]; session_events=[]
for ix,(event_no,ar,eid) in enumerate(matched_activity,1):
    sid=uid("learning-activity-session",f"oulad:{event_no}")
    sessions.append((sid,student_id[ar["id_student"]],eid,"RESOURCE",lesson_id[presentation_version_id[(ar["code_module"],ar["code_presentation"])]],"COMPLETED",Raw("TIMESTAMPTZ '2014-01-01 00:00:00+00:00' + make_interval(days=>%s)" % max(-30,min(90,int(float(ar["date"] or 0))))),Raw("TIMESTAMPTZ '2014-01-01 00:00:00+00:00' + make_interval(days=>%s)" % max(-30,min(90,int(float(ar["date"] or 0))))),Raw("TIMESTAMPTZ '2014-01-01 00:00:00+00:00' + make_interval(days=>%s)" % max(-30,min(90,int(float(ar["date"] or 0))))),max(1,int(ar["sum_click"] or 0))*30))
    session_events.append((uid("learning-activity-event",f"oulad:{event_no}"),sid,uid("client-event",event_no),"COMPLETED",Raw("TIMESTAMPTZ '2014-01-01 00:00:00+00:00' + make_interval(days=>%s)" % max(-30,min(90,int(float(ar["date"] or 0))))),max(1,int(ar["sum_click"] or 0))*30,{"source":"OULAD","code_module":ar["code_module"],"code_presentation":ar["code_presentation"],"id_site":ar["id_site"],"sum_click":int(ar["sum_click"] or 0)}))
if len(sessions)<N:
    # Add controlled synthetic activity to reach the stated table floor.
    for i in range(len(sessions)+1,N+1):
        sid=uid("learning-activity-session",f"synthetic:{i}"); eid=uid("enrollment",f"demo:{i}")
        sessions.append((sid,synthetic_learners[i-1],eid,"LESSON",lesson_id[demo_version_id[("org",i)]],"COMPLETED",Raw(past),Raw(now),Raw(now),900))
        session_events.append((uid("learning-activity-event",f"synthetic:{i}"),sid,uid("client-event",f"synthetic:{i}"),"COMPLETED",Raw(now),900,{"source":"controlled_synthetic","demo_only":True}))
insert("learning_activity_session", ["id","learner_id","enrollment_id","target_type","target_id","status","started_at","last_heartbeat_at","ended_at","credited_seconds"], sessions)
insert("learning_activity_event", ["id","session_id","client_event_id","event_type","occurred_at","credited_seconds","payload"], session_events)
interaction_rows=[]
for i in range(1,N+1):
    if i%2:
        interaction_rows.append((uid("discovery-interaction",i),synthetic_learners[i-1],demo_course_id[("org",i)],None,["VIEW","SAVE","SHARE","SEARCH_CLICK"][i%4],Raw(now)))
    else:
        interaction_rows.append((uid("discovery-interaction",i),synthetic_learners[i-1],None,uid("library-resource",f"generic:{i}"),["VIEW","SAVE","SHARE","SEARCH_CLICK"][i%4],Raw(now)))
insert("discovery_interaction", ["id","user_id","course_id","library_resource_id","interaction_type","occurred_at"], interaction_rows)
notification_ids=[uid("notification",i) for i in range(1,N+1)]
insert("notification", ["id","recipient_user_id","notification_type","subject_type","subject_id","payload","created_at","read_at"], [
    (notification_ids[i-1],synthetic_learners[i-1],"COURSE_DEADLINE_REMINDER","ENROLLMENT",uid("enrollment",f"demo:{i}"),{"demo_only":True,"days_remaining":7},Raw(now),None) for i in range(1,N+1)])
insert("notification_delivery", ["id","notification_id","channel","status","attempts","last_error","attempted_at","delivered_at"], [
    (uid("notification-delivery",i),notification_ids[i-1],"IN_APP","SENT",1,None,Raw(now),Raw(now)) for i in range(1,N+1)])
insert("outbox_event", ["id","event_type","aggregate_type","aggregate_id","payload","status","created_at","published_at","attempts"], [
    (uid("outbox-event",i),"COURSE_ENROLLMENT_COMPLETED","ENROLLMENT",uid("enrollment",f"demo:{i}"),{"demo_only":True},"PUBLISHED",Raw(past),Raw(now),1) for i in range(1,N+1)])

# V010 — Explicit review decisions, invitations, refund records and recommendation snapshots.
review_course_versions=list(dict.fromkeys(version_meta))
insert("course_version_review", ["id","course_version_id","reviewer_user_id","decision","reason","decided_at"], [
    (uid("course-version-review",i),v,admins[i%len(admins)],"APPROVED","Approved synthetic version for local demo",Raw(now)) for i,v in enumerate(review_course_versions,1)])
all_resource_ids=[resource_for_version[v] for v in version_meta]+vle_resource_ids+[uid("library-resource",f"generic:{i}") for i in range(1,N+1)]
insert("library_resource_review", ["id","library_resource_id","reviewer_user_id","decision","reason","decided_at"], [
    (uid("library-resource-review",i),rid,admins[i%len(admins)],"APPROVED","Approved synthetic shared resource",Raw(now)) for i,rid in enumerate(all_resource_ids,1)])
insert("community_content_review", ["id","revision_id","reviewer_user_id","decision","reason","decided_at"], [
    (uid("community-content-review",i),community_revisions[i-1],admins[i%len(admins)],"APPROVED","Approved synthetic community revision",Raw(now)) for i in range(1,N+1)])
insert("community_content_invitation", ["id","content_id","invited_by_user_id","invitee_email","token_hash","status","expires_at","accepted_by_user_id","created_at"], [
    (uid("community-invitation",i),community_ids[i-1],learners[i-1],f"learner{i:03d}@seed.skillproof.invalid",hashlib.sha512(f"community-invite:{i}".encode()).hexdigest(),"ACCEPTED",Raw(future),synthetic_learners[i-1],Raw(past)) for i in range(1,N+1)])
insert("payment_refund", ["id","payment_transaction_id","provider_refund_id","amount_minor","status","reason","requested_at","settled_at"], [
    (uid("payment-refund",i),payment_tx_ids[i-1],f"seed-refund-{i:04d}",500,"REQUESTED","Synthetic refund request; no external provider call",Raw(now),None) for i in range(1,N+1)])
recommendation_runs=[uid("recommendation-run",i) for i in range(1,N+1)]
insert("recommendation_run", ["id","user_id","model_version","input_snapshot_hash","created_at","expires_at"], [
    (recommendation_runs[i-1],synthetic_learners[i-1],"seed-rules-v1",hashlib.sha256(f"recommendation-input:{i}".encode()).hexdigest(),Raw(now),Raw(future)) for i in range(1,N+1)])
insert("recommendation_item", ["run_id","position","course_id","course_version_id","library_resource_id","score","explanation"], [
    (recommendation_runs[i-1],1,demo_course_id[("org",i)] if i%2 else None,demo_version_id[("org",i)] if i%2 else None,uid("library-resource",f"generic:{i}") if i%2==0 else None,0.5+((i%49)/100),{"reason":"seed recommendation","demo_only":True}) for i in range(1,N+1)])
insert("marketing_event", ["id","user_id","event_type","source_type","source_id","payload","occurred_at"], [
    (uid("marketing-event",i),synthetic_learners[i-1],["COURSE_VIEW","RESOURCE_VIEW","SEARCH_CLICK"][i%3],"DEMO_SEED",demo_course_id[("org",i)],{"demo_only":True},Raw(now)) for i in range(1,N+1)])

# V011 — Configuration has a natural cardinality; operational/history tables meet the 100-row floor.
retention_categories=["AUTH_TOKENS","SECURITY_AUDIT","LEARNING_ACTIVITY","DISCOVERY_INTERACTION","NOTIFICATION","OUTBOX_EVENT","PAYMENT_CALLBACK","PAYMENT_TRANSACTION","COMMUNITY_REPORT","RECOMMENDATION","MARKETING_EVENT","RESEARCH_REQUEST"]
policy_ids=[uid("retention-policy",category) for category in retention_categories]
insert("data_retention_policy", ["id","data_category","retention_days","action","enabled","updated_at"], [
    (policy_ids[i-1],category,[30,365,365,180,180,90,365,2555,730,90,365,365][i-1],["DELETE","ANONYMIZE","ARCHIVE"][i%3],True,Raw(now)) for i,category in enumerate(retention_categories,1)])
insert("data_retention_execution", ["id","policy_id","started_at","finished_at","rows_affected","status","error_summary"], [
    (uid("retention-execution",i),policy_ids[(i-1)%len(policy_ids)],Raw(past),Raw(now),i%50,"SUCCEEDED",None) for i in range(1,N+1)])
insert("external_reconciliation_event", ["id","provider","external_reference","local_entity_type","local_entity_id","status","external_snapshot","resolution","detected_at","resolved_at"], [
    (uid("external-reconciliation",i),["PAYMENT","BLOCKCHAIN","OBJECT_STORAGE"][i%3],f"seed-reconciliation-{i:04d}",["PAYMENT_TRANSACTION","CERTIFICATE_CHAIN_OPERATION","MEDIA_STORAGE_OBJECT"][i%3],[payment_tx_ids[(i-1)%N],chain_ops[(i-1)%N],storage_objects[(i-1)%N]][i%3],["OPEN","MATCHED","MISMATCH","RESOLVED"][i%4],{"demo_only":True},"Synthetic local reconciliation sample" if i%4==3 else None,Raw(past),Raw(now) if i%4==3 else None) for i in range(1,N+1)])

sql.append("""DO $seed_battle_skill_check$
DECLARE null_battle record;
DECLARE mismatched_battle record;
BEGIN
  SELECT id AS battle_id INTO null_battle
  FROM battle WHERE skill_id IS NULL ORDER BY id LIMIT 1;
  IF FOUND THEN
    RAISE EXCEPTION 'Seed battle % has no skill_id', null_battle.battle_id;
  END IF;

  SELECT b.id AS battle_id, b.skill_id AS battle_skill_id,
         bq.question_version_id, array_agg(qvs.skill_id ORDER BY qvs.skill_id) AS question_skills
    INTO mismatched_battle
  FROM battle b
  JOIN battle_question bq ON bq.battle_id = b.id
  JOIN question_version_skill qvs ON qvs.question_version_id = bq.question_version_id
  GROUP BY b.id, b.skill_id, bq.question_version_id
  HAVING NOT bool_or(qvs.skill_id = b.skill_id)
  ORDER BY b.id LIMIT 1;
  IF FOUND THEN
    RAISE EXCEPTION 'Seed battle % skill % does not match question version % skills %',
      mismatched_battle.battle_id, mismatched_battle.battle_skill_id,
      mismatched_battle.question_version_id, mismatched_battle.question_skills;
  END IF;
END
$seed_battle_skill_check$;

COMMIT;""")
OUT.write_text("\n".join(sql)+"\n", encoding="utf-8")
manifest={
    "migration_baseline":"SkillProof V001-V027 (131 tables)",
    "import_schema_minimum":"SkillProof V001-V027",
    "tables_without_seed_rows":["learner_wallet_binding"],
    "seed_insert_tables":len(counts),
    "migration_seeded_singletons":{"question_bank":1},
    "inserted_rows":sum(counts.values()),
    "table_rows":{"question_bank":1,**dict(sorted(counts.items()))},
    "source_sample_rows":{
        "OULAD": {"courses":len(course_rows),"studentInfo":len(student_rows),"studentRegistration":len(registration_rows),"studentAssessment":len(read_csv('oulad_studentAssessment.csv')),"studentVle":len(activity_rows),"vle":len(vle_rows),"assessments":len(read_csv('oulad_assessments.csv'))},
        "CommonsenseQA_used":len(question_rows),
        "CommonsenseQA_full_train_parquet_rows":9741
    },
    "synthetic_records_are_demo_only":True,
    "note":"question_bank is seeded by V004 migration; learner_wallet_binding is intentionally empty because wallet bindings must be verified through the application flow; all other listed rows are emitted in seed_data.sql"
}
(ROOT/"seed_manifest.json").write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
print(f"Wrote {OUT} ({OUT.stat().st_size} bytes), {sum(counts.values())} inserted rows across {len(counts)} tables (+ question_bank singleton from migration)")
for table in sorted(counts):
    print(f"{table}: {counts[table]}")

