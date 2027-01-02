package com.medicare.backend.features.ocr.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.ocr.dto.request.ParseOcrRequest;
import com.medicare.backend.features.ocr.dto.response.ParsedMedicationDto;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationItemDto;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationPayloadDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProviderOcrServiceImplTest {

    @Mock
    private AiGatewayClient aiGatewayClient;

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private AiQuotaService aiQuotaService;

    @Mock
    private AiChatIdempotencyRecordRepository idempotencyRecordRepository;

    private ProviderOcrServiceImpl service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new ProviderOcrServiceImpl(aiGatewayClient, familySecurityUtil, aiQuotaService, idempotencyRecordRepository, new ObjectMapper());
        user = User.builder()
                .email("user@example.test")
                .fullName("User")
                .build();
        user.setId(42L);
    }

    @Test
    void parseRawTextToMedications_mapsMedicineOnlyPayload() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Paracetamol 500mg, ngay 2 lan");
        request.setConsentGiven(true);
        StructuredOcrMedicationItemDto item = StructuredOcrMedicationItemDto.builder()
                .name("Paracetamol")
                .strength("500mg")
                .form("tablet")
                .doseInstruction("1 viên/lần")
                .frequency("twice_daily")
                .durationDays(3)
                .route("oral")
                .confidence(0.9)
                .warnings(List.of("Kiểm tra lại liều theo cân nặng"))
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(StructuredOcrMedicationPayloadDto.builder()
                .schemaVersion("ocr.medication.v1")
                .documentType("prescription")
                .confidence(0.9)
                .medications(List.of(item))
                .warnings(List.of())
                .rawText(request.getRawText())
                .build());

        List<ParsedMedicationDto> result = service.parseRawTextToMedications(request);

        assertEquals(1, result.size());
        assertEquals("Paracetamol 500mg", result.get(0).getMedicineName());
        assertEquals(MedicationFrequency.TWICE_DAILY, result.get(0).getFrequency());
        assertEquals("twice_daily", result.get(0).getFrequencySource());
        assertEquals(2, result.get(0).getTimesPerDay());
        assertEquals(false, result.get(0).isFrequencyRequiresReview());
        assertEquals(3, result.get(0).getDurationDays());

        InOrder inOrder = inOrder(familySecurityUtil, aiQuotaService, aiGatewayClient);
        inOrder.verify(familySecurityUtil).getCurrentUser();
        inOrder.verify(aiQuotaService).checkQuota(42L, "ocr");
        inOrder.verify(aiGatewayClient).parseMedicine(request.getRawText());
    }

    @Test
    void parseRawTextToMedications_keepsAmbiguousItemForReview() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Medicine A when needed; Medicine B after meals");
        request.setConsentGiven(true);
        StructuredOcrMedicationItemDto known = StructuredOcrMedicationItemDto.builder()
                .name("Medicine A")
                .frequency("PRN")
                .build();
        StructuredOcrMedicationItemDto ambiguous = StructuredOcrMedicationItemDto.builder()
                .name("Medicine B")
                .frequency("after meals")
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder()
                        .medications(List.of(known, ambiguous))
                        .build());

        List<ParsedMedicationDto> result = service.parseRawTextToMedications(request);

        assertEquals(2, result.size());
        assertEquals(MedicationFrequency.AS_NEEDED, result.get(0).getFrequency());
        assertEquals(false, result.get(0).isFrequencyRequiresReview());
        assertEquals(MedicationFrequency.CUSTOM, result.get(1).getFrequency());
        assertEquals("after meals", result.get(1).getFrequencySource());
        assertEquals(true, result.get(1).isFrequencyRequiresReview());
        assertEquals(null, result.get(1).getTimesPerDay());
    }

    @Test
    void parseRawTextToMedications_readsVietnameseFrequency() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Ba thuốc");
        request.setConsentGiven(true);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder()
                        .medications(List.of(
                                StructuredOcrMedicationItemDto.builder().name("A").frequency("2 lần/ngày").build(),
                                StructuredOcrMedicationItemDto.builder().name("B").frequency("ngày 4 lần").build(),
                                StructuredOcrMedicationItemDto.builder().name("C").frequency("Khi sốt").build(),
                                StructuredOcrMedicationItemDto.builder().name("D").frequency("2-3 lần/ngày").build()))
                        .build());

        List<ParsedMedicationDto> result = service.parseRawTextToMedications(request);

        assertEquals(List.of(MedicationFrequency.TWICE_DAILY, MedicationFrequency.CUSTOM,
                        MedicationFrequency.AS_NEEDED, MedicationFrequency.CUSTOM),
                result.stream().map(ParsedMedicationDto::getFrequency).toList());
        assertEquals(java.util.Arrays.asList(2, 4, null, null),
                result.stream().map(ParsedMedicationDto::getTimesPerDay).toList());
        assertEquals(List.of(false, false, false, true),
                result.stream().map(ParsedMedicationDto::isFrequencyRequiresReview).toList());
        assertEquals("2 lần/ngày", result.get(0).getFrequencySource());
    }

    private ParsedMedicationDto parseOne(StructuredOcrMedicationItemDto item) {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Một thuốc");
        request.setConsentGiven(true);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder().medications(List.of(item)).build());
        return service.parseRawTextToMedications(request).get(0);
    }

    @Test
    void parseRawTextToMedications_findsTheFrequencyInTheDoseWhenItsOwnFieldIsEmpty() {
        ParsedMedicationDto beforeBreakfast = parseOne(StructuredOcrMedicationItemDto.builder()
                .name("Esomeprazol").doseInstruction("Uống 1 viên nang trước ăn sáng").build());
        assertEquals(1, beforeBreakfast.getTimesPerDay());
        assertEquals(MedicationFrequency.ONCE_DAILY, beforeBreakfast.getFrequency());
        assertFalse(beforeBreakfast.isFrequencyRequiresReview());
        assertNull(beforeBreakfast.getFrequencySource());

        // "Khi" in a long instruction may be about something else, so as-needed is never taken from it.
        for (String unclear : List.of("Uống 1 viên", "Uống 1 viên khi sốt")) {
            ParsedMedicationDto item = parseOne(StructuredOcrMedicationItemDto.builder()
                    .name("Thuốc").doseInstruction(unclear).build());
            assertNull(item.getTimesPerDay());
            assertTrue(item.isFrequencyRequiresReview());
        }
        // What the frequency itself says is never overruled.
        assertTrue(parseOne(StructuredOcrMedicationItemDto.builder().name("Thuốc").frequency("2-3 lần/ngày")
                .doseInstruction("Uống 1 viên buổi sáng").build()).isFrequencyRequiresReview());
    }

    @Test
    void parseRawTextToMedications_writesNotesPeopleCanRead() {
        ParsedMedicationDto result = parseOne(StructuredOcrMedicationItemDto.builder()
                .name("A").route("oral").confidence(0.97)
                .warnings(List.of("Không ghi số ngày.", "Chưa rõ hàm lượng"))
                .build());

        assertEquals("Đường dùng: uống. Cần kiểm tra: Không ghi số ngày; Chưa rõ hàm lượng.", result.getNotes());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "topical | Đường dùng: dùng ngoài.",
            "inhaled | Đường dùng: hít.",
            "unknown | null",
            "other | null",
    })
    void parseRawTextToMedications_translatesRoute(String route, String notes) {
        assertEquals(notes, parseOne(StructuredOcrMedicationItemDto.builder()
                .name("A").route(route).confidence(0.9).build()).getNotes());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Oresol 245 | 245 | Oresol 245",
            "Amoxicillin 250mg | 250 mg | Amoxicillin 250mg",
            "Siro ho Prospan 100ml | null | Siro ho Prospan 100ml",
            "Vitamin C 1000mg | 100 | Vitamin C 1000mg 100",
            "Augmentin 1.250mg | 250mg | Augmentin 1.250mg 250mg",
            "Paracetamol | 500mg | Paracetamol 500mg",
            "Natri clorid 0,9% 10ml | 0,9% | Natri clorid 0,9% 10ml",
            "Siro A 5 ml 100 ml | 5ml | Siro A 5 ml 100 ml",
            "Thuốc B 2 500mg | 2500mg | Thuốc B 2 500mg 2500mg",
    })
    void parseRawTextToMedications_addsStrengthOnlyOnce(String name, String strength, String expected) {
        assertEquals(expected, parseOne(StructuredOcrMedicationItemDto.builder()
                .name(name).strength(strength).build()).getMedicineName());
    }

    @Test
    void parseRawTextToMedications_enforcesQuotaBeforeCallingAiGateway() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Medication X 10mg");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder()
                        .medications(List.of())
                        .build());

        service.parseRawTextToMedications(request);

        verify(aiQuotaService).checkQuota(42L, "ocr");
        verify(aiGatewayClient).parseMedicine(request.getRawText());
    }

    @Test
    void parseRawTextToMedications_quotaExceeded_throwsExceptionAndDoesNotCallGateway() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Medication X 10mg");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        doThrow(new RateLimitExceededException("Quota exceeded"))
                .when(aiQuotaService).checkQuota(42L, "ocr");

        assertThrows(RateLimitExceededException.class, () -> service.parseRawTextToMedications(request));

        verify(aiQuotaService).checkQuota(42L, "ocr");
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void parseRawTextToMedications_nullPayload_throwsUpstreamServiceException() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Medication X 10mg");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(null);

        assertThrows(UpstreamServiceException.class, () -> service.parseRawTextToMedications(request));

        verify(aiQuotaService).checkQuota(42L, "ocr");
        verify(aiGatewayClient).parseMedicine(request.getRawText());
    }

    @Test
    void parseRawTextToMedications_nullMedicationList_throwsUpstreamServiceException() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Medication X 10mg");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder().build());

        assertThrows(UpstreamServiceException.class, () -> service.parseRawTextToMedications(request));
    }

    @Test
    void parseRawTextToMedications_missingName_doesNotCreateLiteralNullPrefix() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("500mg");
        request.setConsentGiven(true);
        StructuredOcrMedicationItemDto item = StructuredOcrMedicationItemDto.builder()
                .strength("500mg")
                .frequency("daily")
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder()
                        .medications(List.of(item))
                        .build());

        List<ParsedMedicationDto> result = service.parseRawTextToMedications(request);

        assertEquals("500mg", result.get(0).getMedicineName());
    }

    @Test
    void parseRawTextToMedications_reusesCompletedKeyedResponseWithoutQuotaOrGatewayCall() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Paracetamol 500mg");
        request.setConsentGiven(true);
        StructuredOcrMedicationItemDto item = StructuredOcrMedicationItemDto.builder()
                .name("Paracetamol")
                .strength("500mg")
                .frequency("daily")
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);

        when(idempotencyRecordRepository.saveAndFlush(any(AiChatIdempotencyRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(aiGatewayClient.parseMedicine(request.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder().medications(List.of(item)).build());

        List<ParsedMedicationDto> first = service.parseRawTextToMedications(request, "ocr-key");
        ArgumentCaptor<AiChatIdempotencyRecord> claimCaptor =
                ArgumentCaptor.forClass(AiChatIdempotencyRecord.class);
        verify(idempotencyRecordRepository).saveAndFlush(claimCaptor.capture());

        when(idempotencyRecordRepository.findByUserIdAndKeyHash(
                42L,
                claimCaptor.getValue().getKeyHash()
        )).thenReturn(Optional.of(claimCaptor.getValue()));
        clearInvocations(aiQuotaService, aiGatewayClient);

        List<ParsedMedicationDto> second = service.parseRawTextToMedications(request, "ocr-key");

        assertEquals(first, second);
        verifyNoInteractions(aiQuotaService);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void parseRawTextToMedications_rejectsKeyedRequestWithDifferentPayload() {
        ParseOcrRequest firstRequest = new ParseOcrRequest();
        firstRequest.setRawText("Paracetamol 500mg");
        firstRequest.setConsentGiven(true);
        ParseOcrRequest secondRequest = new ParseOcrRequest();
        secondRequest.setRawText("Ibuprofen 200mg");
        secondRequest.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);

        when(idempotencyRecordRepository.saveAndFlush(any(AiChatIdempotencyRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(aiGatewayClient.parseMedicine(firstRequest.getRawText())).thenReturn(
                StructuredOcrMedicationPayloadDto.builder().medications(List.of()).build());

        service.parseRawTextToMedications(firstRequest, "ocr-key");
        ArgumentCaptor<AiChatIdempotencyRecord> claimCaptor =
                ArgumentCaptor.forClass(AiChatIdempotencyRecord.class);
        verify(idempotencyRecordRepository).saveAndFlush(claimCaptor.capture());
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(
                42L,
                claimCaptor.getValue().getKeyHash()
        )).thenReturn(Optional.of(claimCaptor.getValue()));
        clearInvocations(aiQuotaService);

        assertThrows(BadRequestException.class,
                () -> service.parseRawTextToMedications(secondRequest, "ocr-key"));
        verifyNoInteractions(aiQuotaService);
    }

    @Test
    void parseRawTextToMedications_missingOrFalseConsent_throwsBadRequestAndDoesNotCheckQuotaOrCallGateway() {
        ParseOcrRequest falseConsentRequest = new ParseOcrRequest();
        falseConsentRequest.setRawText("Medication X 10mg");
        falseConsentRequest.setConsentGiven(false);

        assertThrows(BadRequestException.class, () -> service.parseRawTextToMedications(falseConsentRequest));

        ParseOcrRequest nullConsentRequest = new ParseOcrRequest();
        nullConsentRequest.setRawText("Medication X 10mg");

        assertThrows(BadRequestException.class, () -> service.parseRawTextToMedications(nullConsentRequest));

        verifyNoInteractions(aiQuotaService);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void parseRawTextToMedications_blankRawText_failsBeforeAuthenticationQuotaOrGateway() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("   ");
        request.setConsentGiven(true);

        assertThrows(BadRequestException.class, () -> service.parseRawTextToMedications(request));

        verifyNoInteractions(familySecurityUtil, aiQuotaService, aiGatewayClient);
    }
}
