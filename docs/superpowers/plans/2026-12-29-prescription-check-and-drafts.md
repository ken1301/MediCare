# Đối chiếu đơn thuốc và bản nháp có xác nhận (A1, A2): kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sau khi rà đơn đã quét, người dùng thấy thuốc trùng hoạt chất, khớp dị ứng hoặc chưa kiểm tra được, rồi xác nhận một lần để lưu cả đơn và gửi yêu cầu tái khám.

**Architecture:**
- Mọi luật đối chiếu chạy ở backend trong gói mới `features/careagent`. Không gọi AI ở bất kỳ bước nào.
- Bản nháp nằm trong bảng `action_drafts`. Lúc xác nhận, backend khóa nháp, tính lại đối chiếu, rồi gọi `MedicationService.createMedication` hoặc `BookingService.createBookingRequest` sẵn có trong cùng một giao dịch.
- App giữ màn rà đơn hiện tại. Khi bật cờ, nút lưu cuối màn được thay bằng thẻ đối chiếu và thẻ tái khám.

**Tech Stack:** Spring Boot 3.5 / Java 17 / Flyway / PostgreSQL 16; React Native 0.87 + TypeScript + Jest.

**Spec:** `docs/superpowers/specs/2026-12-29-care-agent-design.md` (mục 5.1–5.5, 5.7–5.9; bước A1 và A2 ở mục 7)

## Global Constraints

- Commit message tiếng Anh, thể mệnh lệnh, **không** có dòng `Co-Authored-By` hay `Generated with`. Chỉ commit và push khi Kiệt đã cho phép; bước "Commit" dưới đây áp dụng khi đã có phép.
- Hai nhánh, mỗi nhánh một PR: `feature/prescription-check` (Task 1–6) và `feature/action-drafts` (Task 7–12, tách từ `main` sau khi nhánh đầu đã gộp).
- Migration của kế hoạch này chỉ có **V54** và **V55**. Không sửa migration cũ. V56 thuộc A3.
- Đường dẫn Java viết tắt: `BE` = `apps/backend/src/main/java/com/medicare/backend/features`, `BT` = `apps/backend/src/test/java/com/medicare/backend/features`.
- Quyền: đối chiếu, tạo nháp, xác nhận đều gọi `FamilySecurityUtil.checkCanWriteHealthProfile(profileId)`. Nháp của người khác trả **404**.
- Không ghi tên thuốc, dị ứng hay nội dung nháp vào log.
- Không dùng chữ "an toàn" cho kết quả đối chiếu. Câu cố định:
  - `NO_ISSUE_FOUND`: "Không thấy trùng hoạt chất hoặc dị ứng đã khai." Khi hồ sơ chưa khai dị ứng: "Không thấy trùng hoạt chất."
  - `UNKNOWN_MEDICINE`: "Chưa kiểm tra được thuốc này."
  - Ô xác nhận: "Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này"
- Cờ mặc định tắt: `APP_FEATURE_CARE_AGENT_ENABLED` (`app.features.care-agent-enabled`) và `RN_FEATURE_AI_AGENT_ENABLED`. Tắt cờ thì màn quét đơn chạy đúng như hiện nay.
- "Hôm nay" ở backend tính theo múi giờ `Asia/Ho_Chi_Minh`.
- RN: màu và chữ từ `tokens.ts`, nút ≥ 48dp, `accessibilityLabel` tiếng Việt, trạng thái luôn có chữ kèm màu.
- Kiểm trước khi báo xong mỗi nhánh: `.\mvnw.cmd test`; `npm exec -- tsc --noEmit`, `npm run lint`, `npm test -- --runInBand` (mốc hiện tại 495 test đạt); chạy trên emulator.

## Chỗ khác bản thiết kế

| Điểm | Bản thiết kế | Kế hoạch | Lý do |
| --- | --- | --- | --- |
| Giờ tái khám | Chọn buổi | Chọn buổi bằng các giờ có sẵn (`preferredTimes` trong `bookingTime.ts`) | API từ chối hai lịch trùng đúng giờ. Gán một giờ cố định cho cả buổi thì người thứ hai luôn bị từ chối |
| Khi đối chiếu đổi | 409 kèm kết quả mới | 409, app tải lại nháp để lấy kết quả mới | `ApiError` của app không mang dữ liệu; `GET` nháp luôn tính lại nên cho cùng kết quả |
| API dị ứng | Chỉ có `PUT` | Thêm `GET` cùng đường dẫn | Màn sửa cần đọc giá trị hiện có |
| Thuốc đang uống ngoài danh mục | Chưa nói tới | Trả `uncheckedActiveMedicines` và hiện ra | Nếu im lặng, người dùng tưởng đã so với mọi thuốc |

## Review Focus

1. **Xác nhận thành công nhưng mất phản hồi, app bị tắt.** Mở lại app phải thấy đơn đã lưu, không được lưu lần hai. Test ở Task 8 và 11.
2. **Thuốc phối hợp chỉ nhận ra một phần** ("Paracetamol 500mg + Codein 30mg"): phải có `UNKNOWN_MEDICINE`, không được báo không có vấn đề. Test ở Task 2.
3. **Người nhà thêm thuốc trùng trong lúc thẻ đối chiếu đang mở:** xác nhận bị chặn, thẻ hiện cảnh báo mới. Test ở Task 8 và 11.
4. **"Tái khám nếu sốt cao"** hoặc ngày tái khám đã qua: không được tự điền ngày. Test ở Task 9.
5. **Đổi người được chăm sóc hoặc bị gỡ quyền khi nháp còn mở:** không lưu nhầm hồ sơ, trả 403. Test ở Task 8.

---

## Nhánh 1: `feature/prescription-check`

### Task 1: Danh mục thuốc dùng chung

**Files:**
- Create: `apps/mobile-rn/src/screens/medicineCatalogData.json`, `apps/backend/src/main/resources/medicine-catalog.json` (hai file giống hệt nhau)
- Create: `evals/medicine-names.json`
- Create: `BE/careagent/catalog/MedicineCatalog.java`
- Modify: `apps/mobile-rn/src/screens/medicineCatalog.ts`
- Test: `BT/careagent/catalog/MedicineCatalogTest.java`, `apps/mobile-rn/__tests__/medicineCatalog.test.ts`

**Interfaces — Produces:**
- JSON: `{ "entries": [{ "names": string[], "ingredients": string[] }], "groups": [{ "key": string, "label": string, "ingredients": string[] }] }`
- Java `@Component MedicineCatalog`:
  - `record Match(Set<String> ingredients, boolean complete)`
  - `Match match(String medicineName)`: hợp hoạt chất của **mọi** tên khớp; `complete=false` khi không khớp gì hoặc còn thành phần không nhận ra
  - `Set<String> groupKeysOf(String ingredient)`, `boolean hasIngredient(String)`, `boolean hasGroup(String)`, `String label(DrugAllergyKind kind, String key)` (Task 3 dùng; `enum DrugAllergyKind { INGREDIENT, GROUP }` tạo tại `BE/healthprofile/enums`)
- TS: giữ nguyên các hàm đang có; thêm `drugAllergyOptions(): { kind: 'INGREDIENT' | 'GROUP'; key: string; label: string }[]` (nhóm đứng trước, hoạt chất xếp theo chữ cái)

Nhóm bản đầu, chỉ gồm hoạt chất đã có trong danh mục:

| key | label | ingredients |
| --- | --- | --- |
| `penicillin` | Nhóm penicillin | amoxicillin |
| `cephalosporin` | Nhóm cephalosporin | cefuroxim, cefixim, cefalexin |
| `macrolid` | Nhóm macrolid | azithromycin, clarithromycin |
| `nsaid` | Nhóm kháng viêm không steroid (NSAID) | ibuprofen |

- [ ] **Step 1: Viết `evals/medicine-names.json`**, mảng `{ "name", "ingredients" }`, dùng chung cho Java và Jest: `Hapacol 250mg` → paracetamol; `PANADO1 500mg` → paracetamol; `Paracetam0l 500mg` → paracetamol; `Augmentin 625mg` → amoxicillin, acid clavulanic; `Vitamin D3 400IU` → vitamin D3; `Siro Prospan` → cao lá thường xuân; `Thuốc lạ ABC` → `[]`.
- [ ] **Step 2: Viết test Java trước**

```java
@ParameterizedTest @MethodSource("sharedNames")
void matchesTheSameIngredientsAsTheApp(String name, Set<String> expected) {
    assertEquals(expected, catalog.match(name).ingredients());
}
@Test void unionsEveryListedPart() {
    var match = catalog.match("Paracetamol 325mg + Ibuprofen 200mg");
    assertEquals(Set.of("paracetamol", "ibuprofen"), match.ingredients());
    assertTrue(match.complete());
}
@Test void partlyKnownCombinationIsIncomplete() {
    var match = catalog.match("Paracetamol 500mg + Codein 30mg");
    assertEquals(Set.of("paracetamol"), match.ingredients());
    assertFalse(match.complete());
}
@Test void ingredientNamesCountAsKnownParts() {
    assertTrue(catalog.match("Amoxicillin 500mg + Acid clavulanic 125mg").complete());
}
@Test void strengthPerUnitIsNotASecondMedicine() {
    assertTrue(catalog.match("Hapacol 250mg/gói").complete());
    assertTrue(catalog.match("Amoxicillin 250mg/5ml").complete());
}
@Test void unknownOrBlankIsIncomplete() {
    assertFalse(catalog.match("Thuốc lạ ABC").complete());
    assertFalse(catalog.match(" ").complete());
}
@Test void everyGroupIngredientExistsInTheCatalog() { /* mọi groups[].ingredients có trong entries */ }
```

- [ ] **Step 3: Chạy** `.\mvnw.cmd test "-Dtest=MedicineCatalogTest"`. Expected: lỗi biên dịch vì chưa có `MedicineCatalog`.
- [ ] **Step 4: Tạo JSON** từ 37 mục trong `medicineCatalog.ts`, thêm `groups`. `medicineCatalog.ts` import JSON thay cho hằng `CATALOG` (bật `resolveJsonModule` nếu tsc đòi).
- [ ] **Step 5: Viết `MedicineCatalog`.** Quy tắc gấp dấu, tách từ và `1→l`, `0→o` chép đúng `textFold.ts`, `wordsOf`, `ocrLetters`. Tách phần theo `+`, và theo `/` khi vế sau bắt đầu bằng chữ và không phải đơn vị (`vien, goi, ong, ml, mg, g, lieu, nhat, giot, chai, lo, tuyp`). Phần nào không chứa tên hoặc hoạt chất đã biết thì `complete=false`.
- [ ] **Step 6: Thêm test Jest:** chạy chung `evals/medicine-names.json` qua `findMedicine`; hai file JSON phải bằng nhau (`expect(appCatalog).toEqual(JSON.parse(fs.readFileSync(backendPath)))`); `drugAllergyOptions()[0].kind` là `GROUP`.
- [ ] **Step 7: Chạy** test Java ở Step 3 và `npm test -- medicineCatalog ocrParse ocrEval OcrScreen`. Expected: PASS, test cũ không đổi.
- [ ] **Step 8: Commit** `Share the medicine catalog with the backend`

### Task 2: Luật đối chiếu

**Files:**
- Create: `BE/careagent/check/PrescriptionChecker.java`, `CheckFindingCode.java`, `CheckFinding.java`, `CheckItem.java`, `PrescriptionCheckResult.java`
- Create: `BE/healthprofile/enums/DrugAllergyStatus.java` (`NOT_DECLARED, NONE, DECLARED`)
- Test: `BT/careagent/check/PrescriptionCheckerTest.java`

**Interfaces**
- Consumes: `MedicineCatalog.match`, `groupKeysOf`, `label`
- Produces:

```java
enum CheckFindingCode { ALLERGY_MATCH, DUPLICATE_ACTIVE, DUPLICATE_IN_PRESCRIPTION, UNKNOWN_MEDICINE }
record CheckFinding(CheckFindingCode code, String ingredient, String allergyLabel, List<String> otherMedicines) {}
record CheckItem(int index, String medicineName, List<CheckFinding> findings) {}
record PrescriptionCheckResult(List<CheckItem> items, DrugAllergyStatus allergyStatus,
        String allergyNote, List<String> uncheckedActiveMedicines, String checkHash) {}

record DeclaredAllergy(DrugAllergyKind kind, String key) {}
PrescriptionCheckResult check(List<String> names, List<String> activeNames,
        DrugAllergyStatus status, List<DeclaredAllergy> allergies, String allergyNote)
```

`findings` rỗng tương ứng `NO_ISSUE_FOUND`. `ALLERGY_NOT_DECLARED` suy ra từ `allergyStatus`. `checkHash` là SHA-256 hex của toàn bộ kết quả trừ chính nó, tính trên danh sách đã sắp xếp để không phụ thuộc thứ tự đọc từ cơ sở dữ liệu.

- [ ] **Step 1: Viết test**

| Test | Đầu vào | Kết quả |
| --- | --- | --- |
| `groupAllergyMatchesMember` | Augmentin; dị ứng GROUP penicillin | `ALLERGY_MATCH`, ingredient amoxicillin, nhãn "Nhóm penicillin" |
| `ingredientAllergyMatchesOnlyItself` | Cefixim; dị ứng INGREDIENT cefalexin | không có finding |
| `penicillinAllergyDoesNotClaimCephalosporin` | Cefixim; GROUP penicillin | không có finding |
| `sameIngredientAsActive` | Hapacol; đang uống Panadol | `DUPLICATE_ACTIVE`, paracetamol, otherMedicines `[Panadol]` |
| `sameIngredientTwiceInPrescription` | Hapacol, Panadol | cả hai có `DUPLICATE_IN_PRESCRIPTION` |
| `partlyKnownCombinationKeepsBothFindings` | Paracetamol + Codein; đang uống Panadol | `DUPLICATE_ACTIVE` và `UNKNOWN_MEDICINE` |
| `unknownActiveMedicineIsReported` | Hapacol; đang uống "Thuốc lạ ABC" | `uncheckedActiveMedicines = [Thuốc lạ ABC]` |
| `hashIgnoresActiveOrder` | đảo thứ tự thuốc đang uống | cùng `checkHash` |
| `hashChangesWithNewFindingOrStatus` | thêm Panadol đang uống; đổi status | `checkHash` khác |

- [ ] **Step 2: Chạy** `.\mvnw.cmd test "-Dtest=PrescriptionCheckerTest"`. Expected: lỗi biên dịch.
- [ ] **Step 3: Viết `PrescriptionChecker`** là `@Component` thuần, không truy cập cơ sở dữ liệu.
- [ ] **Step 4: Chạy lại.** Expected: PASS.
- [ ] **Step 5: Commit** `Check prescriptions against allergies and current medicines`

### Task 3: Dị ứng thuốc có cấu trúc (V54)

**Files:**
- Create: `apps/backend/src/main/resources/db/migration/V54__add_structured_drug_allergies.sql`
- Create: `BE/healthprofile/entity/HealthProfileDrugAllergy.java`, `repository/HealthProfileDrugAllergyRepository.java`, `service/DrugAllergyService.java`, `controller/DrugAllergyController.java`, `dto/request/UpdateDrugAllergiesRequest.java`, `dto/response/DrugAllergiesResponse.java`
- Modify: `BE/healthprofile/entity/HealthProfile.java` (thêm `drugAllergyStatus`, mặc định `NOT_DECLARED`)
- Test: `BT/healthprofile/DrugAllergyMigrationContractTest.java`, `BT/healthprofile/service/DrugAllergyServiceTest.java`

**Interfaces — Produces:**

```java
record DrugAllergyItem(DrugAllergyKind kind, String key, String label) {}
record DrugAllergiesResponse(DrugAllergyStatus status, List<DrugAllergyItem> items) {}
DrugAllergiesResponse get(Long profileId);                      // checkCanReadHealthProfile
DrugAllergiesResponse update(Long profileId, UpdateDrugAllergiesRequest request); // checkCanWrite...
List<DeclaredAllergy> declared(Long profileId);                 // Task 4 dùng, người gọi đã kiểm quyền
```

`GET` và `PUT /health-profiles/{profileId}/drug-allergies`, body `{ "status": "DECLARED", "items": [{ "kind": "GROUP", "key": "penicillin" }] }`.

```sql
ALTER TABLE health_profiles
    ADD COLUMN drug_allergy_status varchar(20) NOT NULL DEFAULT 'NOT_DECLARED',
    ADD CONSTRAINT chk_health_profiles_drug_allergy_status
        CHECK (drug_allergy_status IN ('NOT_DECLARED', 'NONE', 'DECLARED'));

CREATE TABLE health_profile_drug_allergies (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    health_profile_id bigint NOT NULL REFERENCES health_profiles (id) ON DELETE CASCADE,
    kind varchar(20) NOT NULL CHECK (kind IN ('INGREDIENT', 'GROUP')),
    catalog_key varchar(100) NOT NULL,
    CONSTRAINT uk_health_profile_drug_allergies UNIQUE (health_profile_id, kind, catalog_key)
);
```

- [ ] **Step 1: Viết test migration** theo mẫu `AiChatFeedbackMigrationContractTest`, và test service: `DECLARED` rỗng → 400; `NONE` hoặc `NOT_DECLARED` kèm items → 400; key ngoài danh mục → 400; trùng items được gộp; quá 50 items → 400; người chỉ xem sửa → `AccessDeniedException` và không ghi gì; đổi `DECLARED` → `NONE` xóa hết items cũ.
- [ ] **Step 2: Chạy** `.\mvnw.cmd test "-Dtest=DrugAllergy*"`. Expected: FAIL.
- [ ] **Step 3: Viết migration và code.** `update` khóa hồ sơ bằng `findByIdForUpdateAndDeletedAtIsNull`.
- [ ] **Step 4: Chạy** test trên và `HealthProfile*Test`. Expected: PASS.
- [ ] **Step 5: Commit** `Add structured drug allergies to health profiles`

### Task 4: API đối chiếu và cờ tính năng

**Files:**
- Create: `BE/careagent/check/PrescriptionCheckService.java`, `BE/careagent/controller/PrescriptionCheckController.java`, `BE/careagent/CareAgentFeature.java`, `BE/careagent/dto/PrescriptionCheckRequest.java`
- Modify: `BE/medication/repository/MedicationRepository.java`, `application.yml`, `ProductionRuntimeSafetyPolicy.java` (thêm cờ cạnh `ai-chat-enabled`), `infra/compose/docker-compose.yml`, `infra/compose/docker-compose.distributed.yml`
- Test: `BT/careagent/check/PrescriptionCheckServiceTest.java`, `BT/careagent/controller/PrescriptionCheckControllerTest.java`

**Interfaces — Produces:**
- `PrescriptionCheckResult PrescriptionCheckService.check(Long profileId, List<String> medicineNames)`; hàm này tự kiểm quyền ghi
- `List<Medication> findCurrentByHealthProfileId(Long profileId, LocalDate today)`: `status = ACTIVE` và (`endDate` null hoặc `>= today`)
- `void CareAgentFeature.requireEnabled()`: tắt thì ném `ResourceNotFoundException`
- `POST /health-profiles/{id}/prescription-checks`, body `{ "medicineNames": string[] }`, 1–30 tên, mỗi tên 1–200 ký tự

- [ ] **Step 1: Viết test:** thuốc hết hạn hôm qua không tính, hết hạn hôm nay có tính, `CANCELLED` không tính; hồ sơ chỉ xem → 403; cờ tắt → 404; danh sách rỗng hoặc 31 tên → 422; ô `allergies` có chữ thì trả nguyên văn ở `allergyNote`, chỉ có khoảng trắng thì null.
- [ ] **Step 2: Chạy** `.\mvnw.cmd test "-Dtest=PrescriptionCheck*Test"`. Expected: FAIL.
- [ ] **Step 3: Viết code.**
- [ ] **Step 4: Chạy** `.\mvnw.cmd test` toàn bộ. Expected: PASS.
- [ ] **Step 5: Commit** `Expose the prescription check behind a feature flag`

### Task 5: Mockup (dừng chờ Kiệt duyệt)

- [ ] **Step 1: Vẽ** bốn màn theo `tokens.ts`: khai dị ứng thuốc trong hồ sơ; thẻ đối chiếu (đỏ, vàng, xám, không có vấn đề, dị ứng chưa khai, thuốc đang uống chưa đối chiếu được); thẻ tái khám; trạng thái sau khi lưu. Có bản chữ 200%.
- [ ] **Step 2: Gửi Kiệt.** Chỉ làm Task 6, 10, 11 và 12 sau khi Kiệt đồng ý. Task 7–9 không phụ thuộc mockup.

### Task 6: Khai dị ứng thuốc trên app

**Files:**
- Create: `apps/mobile-rn/src/api/drugAllergies.ts`, `apps/mobile-rn/src/components/DrugAllergyEditor.tsx`
- Modify: `apps/mobile-rn/src/config/runtime.ts`, `babel.config.js`, `apps/mobile-rn/src/screens/MedicalProfileScreen.tsx`, `scripts/Start-RnQaSession.ps1`, `docs/DEVELOPER_HANDOFF.md`
- Test: `apps/mobile-rn/__tests__/DrugAllergyEditor.test.tsx`, `__tests__/babelConfig.test.ts`

**Interfaces — Produces:**
- `CARE_AGENT_FEATURE_ENABLED: boolean`
- `type DrugAllergies = { status: 'NOT_DECLARED' | 'NONE' | 'DECLARED'; items: { kind: 'INGREDIENT' | 'GROUP'; key: string; label: string }[] }`
- `getDrugAllergies(accessToken, profileId, familyId?)`, `updateDrugAllergies(accessToken, profileId, body, familyId?)`
- `<DrugAllergyEditor colors accessToken profileId familyId readOnly onSaved? />` (Task 11 mở lại từ thẻ đối chiếu)

- [ ] **Step 1: Viết test:** ba lựa chọn "Chưa khai", "Không có dị ứng thuốc", "Có dị ứng thuốc"; chọn "Có" mà chưa chọn mục nào thì nút lưu tắt; tìm "peni" ra "Nhóm penicillin"; hồ sơ chỉ xem không có nút sửa; lưu lỗi thì giữ lựa chọn và hiện lỗi; tải lỗi thì có nút thử lại và **không** hiện "Không có dị ứng".
- [ ] **Step 2: Chạy** `npm test -- DrugAllergyEditor babelConfig`. Expected: FAIL.
- [ ] **Step 3: Viết code.** Đặt editor dưới ô dị ứng chữ tự do; ô cũ giữ nguyên. Cờ tắt thì không hiện.
- [ ] **Step 4: Chạy** tsc, lint, toàn bộ Jest. Expected: PASS.
- [ ] **Step 5: Kiểm trên emulator.** Chạy `Run-RnLocalMigrations.ps1` (áp V54), khai penicillin cho Bé Na, tải lại vẫn còn; đăng nhập người chỉ xem thì không sửa được.
- [ ] **Step 6: Commit** `Let caregivers declare drug allergies`, rồi báo Kiệt để mở PR nhánh 1.

---

## Nhánh 2: `feature/action-drafts`

### Task 7: Bản nháp lịch thuốc (V55)

**Files:**
- Create: `apps/backend/src/main/resources/db/migration/V55__add_action_drafts.sql`
- Create: `BE/careagent/draft/ActionDraft.java`, `ActionDraftType.java`, `ActionDraftStatus.java`, `ActionDraftRepository.java`, `ActionDraftService.java`, `ActionDraftRetentionJob.java`, `BE/careagent/controller/ActionDraftController.java`, `BE/careagent/dto/CreateActionDraftRequest.java`, `ActionDraftResponse.java`
- Test: `BT/careagent/draft/ActionDraftMigrationContractTest.java`, `ActionDraftServiceTest.java`, `ActionDraftRetentionJobTest.java`

**Interfaces — Produces:**

```java
enum ActionDraftType { MEDICATION_BATCH, FOLLOW_UP_BOOKING }
enum ActionDraftStatus { PENDING, CONFIRMED, CANCELLED, EXPIRED }

record CreateActionDraftRequest(ActionDraftType type, Long replacesDraftId,
        @Valid List<@Valid CreateMedicationRequest> medications,  // MEDICATION_BATCH: 1–30
        @Valid FollowUpDraft followUp) {}                         // FOLLOW_UP_BOOKING
record FollowUpDraft(LocalDate prescriptionDate, LocalDate suggestedDate) {}

record ActionDraftResponse(Long id, ActionDraftType type, ActionDraftStatus status, Long profileId,
        Instant expiresAt, List<CreateMedicationRequest> medications, FollowUpDraft followUp,
        PrescriptionCheckResult check,      // tính lại mỗi lần đọc khi PENDING và MEDICATION_BATCH
        List<Long> resultIds) {}

ActionDraftResponse create(Long profileId, Long familyId, CreateActionDraftRequest request);
ActionDraftResponse get(Long draftId);
ActionDraftResponse cancel(Long draftId);
```

`POST /health-profiles/{id}/action-drafts`, `GET /action-drafts/{id}`, `POST /action-drafts/{id}/cancel`.

```sql
CREATE TABLE action_drafts (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    creator_user_id bigint NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    health_profile_id bigint NOT NULL REFERENCES health_profiles (id) ON DELETE CASCADE,
    family_id bigint REFERENCES families (id) ON DELETE SET NULL,
    draft_type varchar(30) NOT NULL CHECK (draft_type IN ('MEDICATION_BATCH', 'FOLLOW_UP_BOOKING')),
    status varchar(20) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    payload jsonb NOT NULL,
    confirmed_check jsonb,
    result_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
    expires_at timestamptz NOT NULL,
    confirmed_at timestamptz
);
CREATE INDEX idx_action_drafts_creator ON action_drafts (creator_user_id, health_profile_id, status);
CREATE INDEX idx_action_drafts_expiry ON action_drafts (expires_at);
```

- [ ] **Step 1: Viết test:**
  - tạo nháp thì hạn là 24 giờ và `check` có mặt;
  - `replacesDraftId` đang `PENDING` → nháp cũ thành `CANCELLED`; đã `CONFIRMED` → 409 "Đơn này đã được lưu.", không tạo nháp mới; thuộc người khác hoặc hồ sơ khác → 404;
  - người khác đọc hoặc hủy → 404; mất quyền ghi → 403; hủy nháp đã `CONFIRMED` → 409; hủy hai lần không lỗi;
  - quá hạn thì `GET` trả `EXPIRED`;
  - `type` không khớp phần dữ liệu đi kèm → 400;
  - thêm thuốc trùng sau khi tạo nháp thì `GET` trả `checkHash` khác;
  - job: nháp `PENDING` quá hạn chuyển `EXPIRED`; nháp mọi trạng thái quá hạn 7 ngày có `payload='{}'` và `confirmed_check=null`, `result_ids` giữ nguyên.
- [ ] **Step 2: Chạy** `.\mvnw.cmd test "-Dtest=ActionDraft*Test"`. Expected: FAIL.
- [ ] **Step 3: Viết code.** Cột JSON dùng `@JdbcTypeCode(SqlTypes.JSON)` như `AiChatConsent`. Mọi endpoint gọi `CareAgentFeature.requireEnabled()`. Job chạy mỗi giờ, mỗi lần tối đa 200 dòng.
- [ ] **Step 4: Chạy lại.** Expected: PASS.
- [ ] **Step 5: Commit** `Store reviewable action drafts`

### Task 8: Xác nhận

**Files:**
- Create: `BE/careagent/dto/ConfirmActionDraftRequest.java`, `BE/careagent/draft/ActionDraftConfirmService.java`
- Modify: `ActionDraftController.java`, `ActionDraftRepository.java` (`findByIdForUpdate`, khóa `PESSIMISTIC_WRITE`)
- Test: `BT/careagent/draft/ActionDraftConfirmServiceTest.java`, `ActionDraftConfirmIntegrationTest.java` (dựng dữ liệu theo `MedicationCheckInConcurrencyIntegrationTest`)

**Interfaces — Produces:** `POST /action-drafts/{id}/confirm`

```java
record ConfirmActionDraftRequest(
        String acceptedCheckHash, List<Integer> acknowledgedAllergyItems,   // MEDICATION_BATCH
        @Valid FollowUpBooking booking) {}                                  // FOLLOW_UP_BOOKING
record FollowUpBooking(Long doctorId, BookingRequestType requestType, Instant preferredAt,
        String preferredTimeNote, String message, boolean shareMedicines) {}
ActionDraftResponse confirm(Long draftId, ConfirmActionDraftRequest request);
```

Thứ tự trong một `@Transactional`:
1. Khóa nháp; không phải người tạo → 404.
2. `checkCanWriteHealthProfile`.
3. `CONFIRMED` → trả kết quả cũ. `CANCELLED` hoặc `EXPIRED` → 409.
4. Khóa hồ sơ bằng `findByIdForUpdateAndDeletedAtIsNull`, để hai nháp của cùng hồ sơ không xác nhận chồng nhau.
5. **Thuốc:** tính lại đối chiếu. `checkHash` khác `acceptedCheckHash` → 409 "Kết quả đối chiếu đã thay đổi. Vui lòng xem lại." Có `ALLERGY_MATCH` mà index không nằm trong `acknowledgedAllergyItems` → 400. Rồi gọi `createMedication(profileId, item, "action-draft-" + draftId + "-" + index)` cho từng thuốc.
6. **Phiếu khám:** dựng `CreateBookingRequest` với `clientRequestId = "action-draft-" + draftId` (API đòi 8–80 ký tự, nên `draft-1` là quá ngắn), `familyId` của nháp, và ghi chú:
   - "Tái khám theo đơn ngày 24/12/2026." hoặc "Tái khám theo đơn thuốc đã quét." khi không có ngày;
   - thêm `message` nếu có;
   - khi `shareMedicines=true`, thêm "Thuốc đang dùng: A; B." lấy từ `findCurrentByHealthProfileId`; vượt 2.000 ký tự thì trả 400, không cắt âm thầm.
7. Ghi `CONFIRMED`, `confirmed_check`, `result_ids`.

- [ ] **Step 1: Viết test đơn vị** cho từng nhánh rẽ trên, thêm: `requestType=ONLINE_CHAT` không gửi `preferredAt`; `clientRequestId` của nháp số 1 khớp `[a-zA-Z0-9_-]{8,80}`; `shareMedicines=false` thì ghi chú không chứa tên thuốc nào.
- [ ] **Step 2: Viết test tích hợp:**
  - thuốc thứ hai không hợp lệ → không thuốc nào được lưu, nháp vẫn `PENDING`;
  - hai luồng cùng xác nhận một nháp → mỗi thuốc một dòng, hai phản hồi cùng `resultIds`;
  - thêm Panadol đang uống sau khi tạo nháp Hapacol → 409, không lưu;
  - xác nhận lại sau khi thành công → cùng `resultIds`;
  - bị hạ quyền trong gia đình giữa chừng → 403, không lưu.
- [ ] **Step 3: Chạy** `.\mvnw.cmd test "-Dtest=ActionDraftConfirm*"`. Expected: FAIL.
- [ ] **Step 4: Viết code.**
- [ ] **Step 5: Chạy** `.\mvnw.cmd test` toàn bộ. Expected: PASS.
- [ ] **Step 6: Commit** `Confirm action drafts in one transaction`

### Task 9: Đọc ngày tái khám trên đơn

**Files:**
- Create: `apps/mobile-rn/src/screens/followUpParse.ts`
- Test: `apps/mobile-rn/__tests__/followUpParse.test.ts`

**Interfaces — Produces:**

```ts
export type FollowUp = {
  source: string;                 // câu gốc trên đơn
  date?: string;                  // yyyy-MM-dd, chỉ có khi đọc được và không ở quá khứ
  basis?: 'explicit' | 'prescription_date' | 'today';
};
export function parsePrescriptionDate(rawText: string, today: string): string | undefined;
export function parseFollowUp(rawText: string, today: string): FollowUp | undefined;
```

- [ ] **Step 1: Viết test**, `today = '2026-12-29'`:

| Văn bản | Kết quả |
| --- | --- |
| `Tái khám sau 5 ngày` | date `2027-01-03`, basis `today` |
| `Ngày 24 tháng 12 năm 2026` + `Tái khám sau 1 tuần` | `2026-12-31`, `prescription_date` |
| `Hẹn khám lại ngày 05/01/2027` | `2027-01-05`, `explicit` |
| `TAI KHAM NGAY 5/1/2027` | `2027-01-05`, `explicit` |
| `Tái khám sau 1 tháng` | `2027-01-29`, `today` |
| `Tái khám nếu sốt cao` | chỉ có `source` |
| `Tái khám ngày 20/12/2026` | chỉ có `source` (đã qua) |
| `Tái khám ngày 32/01/2027` | chỉ có `source` |
| `Lời dặn:` xuống dòng `Tái khám sau` xuống dòng `5 ngày` | `2027-01-03` |
| Đơn không nhắc tái khám | `undefined` |

`parsePrescriptionDate`: nhận `Ngày 24/12/2026`; bỏ qua dòng ngày sinh; bỏ qua ngày trong câu tái khám; bỏ qua ngày ở tương lai hoặc cũ hơn 60 ngày.

- [ ] **Step 2: Chạy** `npm test -- followUpParse`. Expected: FAIL.
- [ ] **Step 3: Viết code**, dùng `fold` và `addDays` sẵn có. Ngày cuối tháng khi cộng tháng thì lấy ngày cuối của tháng đích (31/01 + 1 tháng = 28/02).
- [ ] **Step 4: Chạy lại** cùng `ocrParse ocrEval`. Expected: PASS, kết quả tách thuốc không đổi.
- [ ] **Step 5: Commit** `Read the follow-up date from a prescription`

### Task 10: API nháp và thẻ đối chiếu trên app

**Files:**
- Create: `apps/mobile-rn/src/api/actionDrafts.ts`, `apps/mobile-rn/src/components/PrescriptionCheckCard.tsx`
- Test: `apps/mobile-rn/__tests__/PrescriptionCheckCard.test.tsx`, `__tests__/actionDraftsApi.test.ts`

**Interfaces — Produces:**
- Kiểu `ActionDraft`, `PrescriptionCheckResult`, `CheckFinding` đúng tên trường ở Task 2 và 7
- `createActionDraft(accessToken, profileId, body, familyId?)`, `getActionDraft(accessToken, id, familyId?)`, `cancelActionDraft(accessToken, id, familyId?)`, `confirmActionDraft(accessToken, id, body, familyId?)`
- `<PrescriptionCheckCard colors draft profileName isSaving error onEdit onDeclareAllergies onConfirm(acknowledged: number[]) />`

- [ ] **Step 1: Viết test:**
  - câu chữ đúng như Global Constraints và mục 5.2 của bản thiết kế;
  - có `ALLERGY_MATCH` thì nút "Lưu N thuốc vào lịch" tắt tới khi tick đủ mọi thuốc khớp dị ứng;
  - `NOT_DECLARED` hiện một dòng chung và nút "Khai dị ứng thuốc", và câu không có vấn đề là "Không thấy trùng hoạt chất.";
  - `allergyNote` hiện nguyên văn với nhãn "Ghi chú dị ứng, app chưa đối chiếu được";
  - `uncheckedActiveMedicines` hiện "Chưa đối chiếu được với thuốc đang uống: …";
  - tên người được chăm sóc luôn hiện; `checkHash` đổi thì các ô tick bị bỏ;
  - không có chữ "an toàn" trong toàn bộ thẻ.
- [ ] **Step 2: Chạy** `npm test -- PrescriptionCheckCard actionDraftsApi`. Expected: FAIL.
- [ ] **Step 3: Viết code** theo mockup đã duyệt.
- [ ] **Step 4: Chạy lại.** Expected: PASS.
- [ ] **Step 5: Commit** `Show the prescription check before saving`

### Task 11: Nối vào màn quét đơn

**Files:**
- Create: `apps/mobile-rn/src/screens/usePrescriptionDraft.ts` (gọi API và trạng thái nháp, để `OcrScreen.tsx` không phình thêm)
- Modify: `apps/mobile-rn/src/screens/OcrScreen.tsx`, `apps/mobile-rn/App.tsx`
- Test: `apps/mobile-rn/__tests__/OcrPrescriptionDraft.test.tsx`

**Interfaces**
- Consumes: Task 6, 9, 10
- Produces: `OcrScreen` nhận thêm `careAgentEnabled?: boolean` (mặc định `false`; `App.tsx` truyền `CARE_AGENT_FEATURE_ENABLED`); dữ liệu trong `prescriptionStore` có thêm `draftId?: number`, `followUp?: FollowUp`, `prescriptionDate?: string`. Bản lưu cũ thiếu các trường này vẫn mở được.

- [ ] **Step 1: Viết test:**
  - cờ tắt: `OcrScreen.test.tsx` giữ nguyên và đạt, không gọi API nháp;
  - cờ bật: nút cuối màn là "Đối chiếu đơn"; đơn còn lỗi thì không tạo nháp;
  - `draftId` được lưu vào kho **trước** khi hiện thẻ;
  - bấm "Sửa" rồi đối chiếu lại thì gửi `replacesDraftId`;
  - xác nhận trả 409: tải lại nháp; `PENDING` → hiện kết quả mới kèm "Kết quả đối chiếu đã thay đổi. Vui lòng xem lại."; `CONFIRMED` → coi như đã lưu; `EXPIRED` → quay về màn rà, giữ nguyên thuốc;
  - xác nhận lỗi mạng: giữ thẻ, bấm lại dùng cùng nháp;
  - mở lại app khi nháp đã `CONFIRMED`: hiện "Đã thêm N thuốc vào lịch thuốc." và xóa bản lưu;
  - tạo nháp trả 409 "Đơn này đã được lưu.": xử lý như đã lưu;
  - bấm xác nhận hai lần liên tiếp chỉ gửi một request;
  - khai dị ứng xong quay lại thẻ thì đối chiếu được tải lại;
  - thuốc đã lưu theo cách cũ (`status: 'saved'`) không được gửi lại.
- [ ] **Step 2: Chạy** `npm test -- OcrPrescriptionDraft`. Expected: FAIL.
- [ ] **Step 3: Viết code.**
- [ ] **Step 4: Chạy** tsc, lint, toàn bộ Jest. Expected: PASS.
- [ ] **Step 5: Commit** `Save scanned prescriptions through a confirmed draft`

### Task 12: Thẻ tái khám và kiểm toàn luồng

**Files:**
- Create: `apps/mobile-rn/src/components/FollowUpCard.tsx`
- Modify: `apps/mobile-rn/src/screens/OcrScreen.tsx`, `docs/DEVELOPER_HANDOFF.md`
- Test: `apps/mobile-rn/__tests__/FollowUpCard.test.tsx`

**Interfaces — Produces:** `<FollowUpCard colors accessToken profileId familyId profileName followUp prescriptionDate onDone onSkip />`

- [ ] **Step 1: Viết test:**
  - thẻ hiện sau khi lưu thuốc; hiện câu gốc trên đơn; `basis='today'` thì ghi "Tính từ hôm nay vì chưa đọc được ngày trên đơn";
  - không có `date` thì ngày để trống, nút gửi tắt;
  - bác sĩ chọn sẵn là bác sĩ của lịch gần nhất của đúng hồ sơ này nếu còn trong danh sách; không có thì để trống;
  - khám tại cơ sở: hiện giờ từ `preferredTimes`, buổi hết chỗ thì tắt; tư vấn trực tuyến: chỉ có ô ghi mong muốn, không gửi `preferredAt`;
  - "Gửi kèm danh sách thuốc cho bác sĩ" mặc định tắt;
  - "Để sau" đóng thẻ, không tạo lịch; trùng giờ hoặc hết chỗ thì hiện lỗi của máy chủ và cho chọn lại trên cùng nháp;
  - gửi thành công thì ghi "Đã gửi yêu cầu, chờ bác sĩ xác nhận", không ghi "đã đặt lịch".
- [ ] **Step 2: Chạy** `npm test -- FollowUpCard`. Expected: FAIL.
- [ ] **Step 3: Viết code.** Nháp phiếu khám tạo khi bấm "Gửi yêu cầu", rồi xác nhận ngay; lần bấm lại dùng cùng nháp.
- [ ] **Step 4: Chạy** tsc, lint, toàn bộ Jest, `.\mvnw.cmd test`. Expected: PASS.
- [ ] **Step 5: Kiểm trên emulator** với dữ liệu giả lập, sau khi áp V55 và bật hai cờ:
  1. Bé Na dị ứng penicillin, đang uống Panadol. Quét đơn mẫu có Amoxicillin, Hapacol, Prospan và một thuốc lạ. Đủ bốn loại kết quả.
  2. Lưu, xem lịch thuốc có đủ, gửi tái khám, đăng nhập bác sĩ thấy yêu cầu.
  3. Tắt mạng ngay sau khi bấm lưu, mở lại app: không có thuốc trùng.
  4. Tắt cờ: luồng quét đơn cũ vẫn lưu được.
  5. Chữ 200%, sáng và tối.
- [ ] **Step 6: Ghi kết quả**, cập nhật Quick Start về hai cờ. Commit `Offer a follow-up booking after saving a prescription`, rồi báo Kiệt để mở PR nhánh 2.
