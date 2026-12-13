# Read-only snapshot of the RN-local QA database for the 14/12 checklist.
# Runs SELECT statements only, inside a read-only transaction, on the
# medicare-db container. Prints no passwords, tokens or message bodies.
[CmdletBinding()]
param(
  [string]$FamilyNameLike = 'QA1214%',
  [ValidateRange(1, 30)]
  [int]$Days = 2,
  [string]$OutFile
)

$ErrorActionPreference = 'Stop'
# Windows PowerShell 5.1 pipes ASCII by default; keep Vietnamese text intact.
$OutputEncoding = [Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)

& docker inspect medicare-db *> $null
if ($LASTEXITCODE -ne 0) { throw 'Không thấy container medicare-db. Chạy scripts\Start-RnQaSession.ps1 trước.' }

$familyLike = $FamilyNameLike.Replace("'", "''")
$sql = @"
SET default_transaction_read_only = on;
\pset pager off
\echo '== 1. Flyway: 5 migration mới nhất'
SELECT version, description, success, installed_on
FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;

\echo '== 2. V52: cột và chỉ mục gỡ bài trên group_posts'
SELECT column_name, data_type FROM information_schema.columns
WHERE table_name = 'group_posts' AND column_name IN ('deleted_at', 'deleted_by_user_id')
ORDER BY column_name;
SELECT indexname FROM pg_indexes WHERE indexname = 'idx_group_posts_moderation_visibility';
SELECT conname FROM pg_constraint WHERE conname = 'fk_group_posts_deleted_by';

\echo '== 3. Gia đình test: chủ hộ theo families.owner_id và vai trò từng thành viên'
SELECT f.id AS family_id, f.name, o.email AS owner_email, f.updated_at
FROM families f JOIN users o ON o.id = f.owner_id
WHERE f.name ILIKE '$familyLike' ORDER BY f.id;
SELECT f.id AS family_id, u.email, m.role, m.updated_at
FROM family_members m
JOIN families f ON f.id = m.family_id
JOIN users u ON u.id = m.user_id
WHERE f.name ILIKE '$familyLike' ORDER BY f.id, m.role, u.email;
\echo '-- Kiểm tra nhất quán: owner_id phải là đúng một thành viên role OWNER'
SELECT f.id AS family_id,
       count(*) FILTER (WHERE m.role = 'OWNER') AS owner_rows,
       bool_or(m.role = 'OWNER' AND m.user_id = f.owner_id) AS owner_matches
FROM families f LEFT JOIN family_members m ON m.family_id = f.id
WHERE f.name ILIKE '$familyLike' GROUP BY f.id ORDER BY f.id;

\echo '== 4. Thông báo FAMILY gần đây của các thành viên gia đình test'
SELECT n.id, u.email, n.type, n.reference_type, n.reference_id, n.title, n.is_read, n.created_at
FROM notifications n JOIN users u ON u.id = n.user_id
WHERE n.type = 'FAMILY' AND n.created_at > now() - interval '$Days days'
  AND n.user_id IN (
    SELECT m.user_id FROM family_members m JOIN families f ON f.id = m.family_id
    WHERE f.name ILIKE '$familyLike'
    UNION SELECT f.owner_id FROM families f WHERE f.name ILIKE '$familyLike')
ORDER BY n.created_at DESC LIMIT 30;

\echo '== 5. Thông báo trùng (cùng người nhận, loại, đích, tiêu đề) trong $Days ngày'
SELECT n.user_id, n.type, n.reference_type, n.reference_id, n.title, count(*) AS copies,
       min(n.created_at) AS first_at, max(n.created_at) AS last_at
FROM notifications n
WHERE n.created_at > now() - interval '$Days days'
GROUP BY n.user_id, n.type, n.reference_type, n.reference_id, n.title
HAVING count(*) > 1
ORDER BY copies DESC, last_at DESC LIMIT 30;

\echo '== 6. Kiểm duyệt: báo cáo đã xử lý và trạng thái bài bị báo cáo'
SELECT t.id AS ticket_id, t.status, t.reason, t.resolved_at, r.email AS resolved_by,
       p.id AS post_id, p.status AS post_status, p.deleted_at, d.email AS deleted_by
FROM report_tickets t
LEFT JOIN users r ON r.id = t.resolved_by_user_id
LEFT JOIN group_posts p ON p.id = t.reported_post_id
LEFT JOIN users d ON d.id = p.deleted_by_user_id
WHERE t.updated_at > now() - interval '$Days days'
ORDER BY t.updated_at DESC LIMIT 20;

\echo '== 7. eKYC: quyết định gần đây và hết hạn lặp'
SELECT a.doctor_verification_id, a.decision, a.review_method, a.decided_at, a.credential_valid_until
FROM doctor_verification_audit_logs a
WHERE a.decided_at > now() - interval '$Days days'
ORDER BY a.decided_at DESC LIMIT 20;
SELECT a.doctor_verification_id, count(*) AS expired_rows
FROM doctor_verification_audit_logs a
WHERE a.decision = 'EXPIRED'
GROUP BY a.doctor_verification_id HAVING count(*) > 1;
"@

$output = $sql | & docker exec -i medicare-db psql -X -q -v ON_ERROR_STOP=1 -U medicare_user -d medicare_db 2>&1
$exit = $LASTEXITCODE
$text = ($output | Out-String)
$stamp = Get-Date -Format 'yyyy-MM-dd HH:mm:ss'
$report = "MediCare QA DB snapshot $stamp (read-only)`n$text"
Write-Output $report
if ($OutFile) {
  $report | Set-Content -LiteralPath $OutFile -Encoding utf8
  Write-Host "Đã lưu: $OutFile"
}
if ($exit -ne 0) { throw 'Một truy vấn bị lỗi; xem kết quả ở trên.' }
