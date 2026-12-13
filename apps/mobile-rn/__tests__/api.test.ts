import { getBackendHealth } from '../src/api/health';
import { getDashboardOverview } from '../src/api/dashboard';
import {
  createMyHealthProfile,
  getHealthProfileById,
  updateHealthProfile,
} from '../src/api/healthProfile';
import {
  addGrowthRecord,
  getGrowthChart,
  getGrowthRecords,
} from '../src/api/growth';
import {
  createFamily,
  getReceivedInvitations,
  getMyFamilies,
  handleFamilyInvitation,
  joinFamilyByCode,
} from '../src/api/family';
import {
  checkInMedication,
  createMedication,
  getMedications,
  updateMedication,
} from '../src/api/medication';
import {
  administerDose,
  createVaccination,
  getVaccinations,
  updateScheduledDose,
} from '../src/api/vaccination';
import {
  cancelAppointment,
  completeAppointment,
  createAppointment,
  getAppointments,
} from '../src/api/appointment';
import {
  approveBooking,
  cancelBooking,
  declineBookingReschedule,
  createBooking,
  getBookingCapacity,
  getDoctorBookings,
  getDoctors,
  getPatientBookings,
  rejectBooking,
  requestBookingReschedule,
} from '../src/api/booking';
import {
  getConsultationMessages,
  provisionConsultationThread,
} from '../src/api/consultation';
import {
  createCommunityPost,
  createCommunityPostComment,
  getCommunityPostComments,
  getCommunityPosts,
  getDiscoverCommunityGroups,
  getMyCommunityGroups,
  joinCommunityGroup,
  reportCommunityComment,
  reportCommunityPost,
  toggleCommunityPostLike,
} from '../src/api/community';
import {
  getGroupChatMessages,
  reportGroupChatMessage,
  sendGroupChatMessage,
} from '../src/api/groupChat';
import { getFamilyChatMessages } from '../src/api/familyChat';
import { parseOcrText } from '../src/api/ocr';
import {
  deleteReportedContent,
  dismissAdminReport,
  getAdminReports,
} from '../src/api/adminModeration';
import {
  getNotifications,
  markAllNotificationsRead,
} from '../src/api/notifications';
import { getCurrentUser } from '../src/api/auth';
import { ApiError, configureAuthRecovery, requestJson } from '../src/api/http';

describe('RN API client', () => {
  afterEach(() => {
    jest.restoreAllMocks();
    configureAuthRecovery(null);
  });

  it('unwraps the backend ApiResponse data envelope', async () => {
    jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () =>
        JSON.stringify({ success: true, data: { status: 'UP' } }),
    } as Response);

    await expect(getBackendHealth()).resolves.toEqual({ status: 'UP' });
  });

  it('raises a redacted typed error for non-2xx responses', async () => {
    jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 401,
      text: async () => JSON.stringify({ message: 'Unauthorized' }),
    } as Response);

    await expect(requestJson('/auth/me')).rejects.toEqual(
      new ApiError('Unauthorized', 401, '/auth/me'),
    );
  });

  it('uses the booking capacity and reschedule API contract', async () => {
    const responses = [
      {
        morningRemaining: 4,
        afternoonRemaining: 0,
        capacityPerShift: 10,
      },
      { id: 18, rescheduleRequestedAt: '2026-12-14T03:30:00Z' },
      { id: 18, rescheduleDeclineReason: 'Không còn chỗ buổi sáng' },
      { id: 19 },
    ];
    const calls: Array<{ url: string; init?: RequestInit }> = [];
    jest.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      calls.push({ url: String(input), init });
      const data = responses[calls.length - 1];
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ success: true, data }),
      } as Response;
    });

    await expect(
      getBookingCapacity('token', 9, '2026-12-14'),
    ).resolves.toEqual({
      morningRemaining: 4,
      afternoonRemaining: 0,
      capacityPerShift: 10,
    });
    await requestBookingReschedule(
      'token',
      18,
      '2026-12-14T03:30:00.000Z',
    );
    await declineBookingReschedule('token', 18, 'Không còn chỗ buổi sáng');
    await createBooking('token', {
      doctorId: 9,
      healthProfileId: 77,
      requestType: 'OFFLINE_CLINIC',
      note: 'Dữ liệu synthetic',
      preferredAt: '2026-12-14T03:30:00.000Z',
    });

    expect(calls[0].url).toContain(
      '/bookings/doctors/9/capacity?date=2026-12-14',
    );
    expect(calls[1].url).toContain('/bookings/18/reschedule-request');
    expect(JSON.parse(String(calls[1].init?.body))).toEqual({
      scheduledAt: '2026-12-14T03:30:00.000Z',
    });
    expect(calls[2].url).toContain('/bookings/18/reschedule-decline');
    expect(JSON.parse(String(calls[2].init?.body))).toEqual({
      reason: 'Không còn chỗ buổi sáng',
    });
    expect(JSON.parse(String(calls[3].init?.body))).toMatchObject({
      doctorId: 9,
      healthProfileId: 77,
      preferredAt: '2026-12-14T03:30:00.000Z',
    });
  });

  it('leaves session-restore 401 recovery to the refresh coordinator', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 401,
      text: async () => JSON.stringify({ message: 'Expired' }),
    } as Response);
    const recover = jest.fn(async () => 'rotated-access-token');
    configureAuthRecovery(recover);

    await expect(getCurrentUser('expired-access-token')).rejects.toEqual(
      new ApiError('Expired', 401, '/auth/me'),
    );
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(recover).not.toHaveBeenCalled();
  });

  it('refreshes an authenticated request once after a 401', async () => {
    const fetchSpy = jest
      .spyOn(globalThis, 'fetch')
      .mockImplementation(async () => {
        if (fetchSpy.mock.calls.length === 1) {
          return {
            ok: false,
            status: 401,
            text: async () => JSON.stringify({ message: 'Expired' }),
          } as Response;
        }
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({ success: true, data: { ok: true } }),
        } as Response;
      });
    configureAuthRecovery(async () => 'refreshed-access-token');

    await expect(
      requestJson('/secure', { accessToken: 'expired-access-token' }),
    ).resolves.toEqual({ ok: true });
    expect(fetchSpy).toHaveBeenCalledTimes(2);
    expect(fetchSpy.mock.calls[1][1]).toEqual(
      expect.objectContaining({
        headers: expect.objectContaining({
          Authorization: 'Bearer refreshed-access-token',
        }),
      }),
    );
  });

  it('posts profile setup to the authenticated health-profile contract', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 201,
      text: async () => JSON.stringify({ success: true, data: { id: 7 } }),
    } as Response);

    await expect(
      createMyHealthProfile('access-token-test', {
        fullName: 'RN Demo Patient',
        dateOfBirth: '1995-01-01',
        gender: 'OTHER',
      }),
    ).resolves.toEqual({ id: 7 });
    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/health-profiles'),
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({
          Authorization: 'Bearer access-token-test',
        }),
      }),
    );
  });

  it('uses the full health-profile update contract for medical fields', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => JSON.stringify({ success: true, data: { id: 7 } }),
    } as Response);

    await updateHealthProfile('access-token-test', 7, {
      fullName: 'RN Demo Patient',
      dateOfBirth: '1995-01-01',
      gender: 'OTHER',
      bloodType: 'A_POSITIVE',
      allergies: 'Không có',
      emergencyContactPhone: '0900000000',
    });

    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/health-profiles/7/full'),
      expect.objectContaining({
        method: 'PUT',
        body: expect.stringContaining('emergencyContactPhone'),
      }),
    );
  });

  it('scopes a selected family profile read and care request to that family', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => JSON.stringify({ success: true, data: { id: 9 } }),
    } as Response);

    await getHealthProfileById('access-token-test', 9, 4);
    await getMedications('access-token-test', 9, 4);
    expect(fetchSpy).toHaveBeenCalledTimes(2);
    for (const [, request] of fetchSpy.mock.calls) {
      expect(request).toEqual(
        expect.objectContaining({
          headers: expect.objectContaining({ 'X-Family-Id': '4' }),
        }),
      );
    }
  });

  it('keeps P0 family, notification and medication paths typed and authenticated', async () => {
    const savedGroupMessage = {
      _id: 15,
      user: { _id: 7, name: 'RN Demo' },
      text: 'Tin nhắn nhóm RN',
      createdAt: '2026-09-23T08:00:00Z',
    };
    const fetchSpy = jest
      .spyOn(globalThis, 'fetch')
      .mockImplementation(async input => {
        const url = String(input);
        const body = url.includes('/notifications/read-all')
          ? { success: true, data: { unreadCount: 0 } }
          : url.includes('/notifications')
          ? {
              success: true,
              data: {
                content: [],
                page: 0,
                size: 20,
                totalElements: 0,
                totalPages: 0,
                last: true,
              },
            }
          : url.includes('/families')
          ? url.includes('/messages?page')
            ? { success: true, data: { content: [] } }
            : { success: true, data: [] }
          : url.includes('/dashboard')
          ? {
              success: true,
              data: {
                unreadNotifications: 0,
                todayTasks: [],
                tomorrowTasks: [],
              },
            }
          : url.includes('/invitations/9')
          ? { success: true, data: null }
          : url.includes('/invitations')
          ? { success: true, data: [] }
          : url.includes('/vaccinations')
          ? { success: true, data: { content: [] } }
          : url.includes('/vaccination-doses')
          ? { success: true, data: null }
          : url.includes('/appointments')
          ? url.includes('/appointments/v2')
            ? { success: true, data: { content: [] } }
            : { success: true, data: null }
          : url.includes('/bookings')
          ? url.includes('/v2')
            ? { success: true, data: { content: [] } }
            : { success: true, data: null }
          : url.includes('/consultations/threads')
          ? { success: true, data: { content: [] } }
          : url.endsWith('/communities/4/messages')
          ? { success: true, data: savedGroupMessage }
          : url.includes('/communities')
          ? url.includes('/v2/') ||
            url.includes('/posts?page') ||
            url.includes('/comments?page') ||
            url.includes('/messages?page')
            ? { success: true, data: { content: [] } }
            : { success: true, data: null }
          : url.includes('/growth-chart') || url.includes('/growth-records')
          ? { success: true, data: { content: [] } }
          : url.includes('/medications')
          ? { success: true, data: { content: [] } }
          : url.includes('/ocr/parse')
          ? { success: true, data: [] }
          : url.includes('/admin/reports')
          ? url.includes('/dismiss')
            ? { success: true, data: null }
            : { success: true, data: { content: [] } }
          : { success: true, data: null };
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify(body),
        } as Response;
      });

    await expect(getMyFamilies('access-token-test')).resolves.toEqual([]);
    await expect(getDashboardOverview('access-token-test', 7)).resolves.toEqual(
      {
        unreadNotifications: 0,
        todayTasks: [],
        tomorrowTasks: [],
      },
    );
    await getDashboardOverview('access-token-test', 7, 3);
    expect(
      fetchSpy.mock.calls.some(([url]) =>
        String(url).includes('/dashboard/today?familyId=3&profileId=7'),
      ),
    ).toBe(true);
    await expect(getReceivedInvitations('access-token-test')).resolves.toEqual(
      [],
    );
    await expect(
      createFamily('access-token-test', 'Gia đình RN'),
    ).resolves.toEqual([]);
    await expect(
      joinFamilyByCode('access-token-test', 'ABC123'),
    ).resolves.toEqual([]);
    await expect(
      handleFamilyInvitation('access-token-test', 9, 'ACCEPTED'),
    ).resolves.toBeNull();
    await expect(getNotifications('access-token-test')).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(getMedications('access-token-test', 7)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(getVaccinations('access-token-test', 7)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      createVaccination('access-token-test', 7, {
        vaccineName: 'Hexaxim',
        doseNumber: 1,
        status: 'PENDING',
        date: '2026-09-23',
      }),
    ).resolves.toEqual({ content: [] });
    await expect(
      updateScheduledDose('access-token-test', 21, {
        scheduledDate: '2026-10-01',
      }),
    ).resolves.toBeNull();
    await expect(
      administerDose('access-token-test', 21, {
        dateAdministered: '2026-09-23',
      }),
    ).resolves.toBeNull();
    await expect(getAppointments('access-token-test', 7)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      createAppointment('access-token-test', {
        healthProfileId: 7,
        appointmentDate: '2026-10-01T09:00:00Z',
      }),
    ).resolves.toBeNull();
    await expect(
      cancelAppointment('access-token-test', 31),
    ).resolves.toBeNull();
    await expect(
      completeAppointment('access-token-test', 31),
    ).resolves.toBeNull();
    await expect(getDoctors('access-token-test')).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(getPatientBookings('access-token-test')).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(getDoctorBookings('access-token-test')).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      createBooking('access-token-test', {
        doctorId: 12,
        healthProfileId: 7,
        requestType: 'ONLINE_CHAT',
        note: 'Tư vấn sức khỏe',
      }),
    ).resolves.toBeNull();
    await expect(cancelBooking('access-token-test', 31)).resolves.toBeNull();
    await expect(approveBooking('access-token-test', 31)).resolves.toBeNull();
    await expect(
      rejectBooking('access-token-test', 31, 'Không phù hợp lịch'),
    ).resolves.toBeNull();
    await expect(
      provisionConsultationThread('access-token-test', 31),
    ).resolves.toBeNull();
    await expect(
      getConsultationMessages('access-token-test', 41),
    ).resolves.toEqual(expect.objectContaining({ content: [] }));
    await expect(getMyCommunityGroups('access-token-test')).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      getDiscoverCommunityGroups('access-token-test'),
    ).resolves.toEqual(expect.objectContaining({ content: [] }));
    await expect(getCommunityPosts('access-token-test', 4)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      joinCommunityGroup('access-token-test', 4),
    ).resolves.toBeNull();
    await expect(
      createCommunityPost('access-token-test', 4, {
        title: 'Bài RN',
        content: 'Nội dung synthetic',
      }),
    ).resolves.toBeNull();
    await expect(
      toggleCommunityPostLike('access-token-test', 8),
    ).resolves.toBeNull();
    await expect(
      getCommunityPostComments('access-token-test', 8),
    ).resolves.toEqual(expect.objectContaining({ content: [] }));
    await expect(
      createCommunityPostComment('access-token-test', 8, 'Bình luận RN'),
    ).resolves.toBeNull();
    await expect(
      reportCommunityPost('access-token-test', 8, 'Spam'),
    ).resolves.toBeNull();
    await expect(
      reportCommunityComment('access-token-test', 9, 'Sai lệch'),
    ).resolves.toBeNull();
    await expect(getGroupChatMessages('access-token-test', 4)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      sendGroupChatMessage('access-token-test', 4, 'Tin nhắn nhóm RN'),
    ).resolves.toMatchObject({
      id: 15,
      user: { id: 7 },
      text: savedGroupMessage.text,
    });
    await expect(
      reportGroupChatMessage('access-token-test', 15, 'Không phù hợp'),
    ).resolves.toBeNull();
    await expect(
      getFamilyChatMessages('access-token-test', 4),
    ).resolves.toEqual(expect.objectContaining({ content: [] }));
    await expect(getGrowthRecords('access-token-test', 7)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(getGrowthChart('access-token-test', 7)).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      addGrowthRecord('access-token-test', 7, {
        recordDate: '2026-09-23',
        weightKg: 65,
        heightCm: 175,
      }),
    ).resolves.toEqual({ content: [] });
    await expect(
      markAllNotificationsRead('access-token-test'),
    ).resolves.toEqual(expect.objectContaining({ unreadCount: 0 }));
    await expect(
      checkInMedication('access-token-test', 11, 'TAKEN'),
    ).resolves.toBeNull();
    await expect(
      createMedication('access-token-test', 7, {
        medicineName: 'Vitamin D',
        frequency: 'ONCE_DAILY',
        startDate: '2026-09-23',
      }),
    ).resolves.toEqual({ content: [] });
    await expect(
      updateMedication('access-token-test', 11, { notes: 'Sau ăn' }),
    ).resolves.toEqual({ content: [] });
    await expect(
      parseOcrText(
        'access-token-test',
        { rawText: 'Paracetamol 500mg, 1 viên/ngày', consentGiven: true },
        'ocr-test-key',
      ),
    ).resolves.toEqual([]);
    await expect(getAdminReports('access-token-test')).resolves.toEqual(
      expect.objectContaining({ content: [] }),
    );
    await expect(
      dismissAdminReport('access-token-test', 17),
    ).resolves.toBeNull();
    await expect(
      deleteReportedContent('access-token-test', {
        contentType: 'POST',
        postId: 18,
      }),
    ).resolves.toBeNull();

    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/medication-logs/11/check-in'),
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({
          Authorization: 'Bearer access-token-test',
        }),
      }),
    );
    expect(
      fetchSpy.mock.calls.some(([, init]) => init?.method === 'PATCH'),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/health-profiles/7/medications') &&
          init?.method === 'POST',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).endsWith('/families') && init?.method === 'POST',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/families/join-by-code') &&
          init?.method === 'POST',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/invitations/9') && init?.method === 'PUT',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/medications/11') && init?.method === 'PUT',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/ocr/parse') &&
          init?.method === 'POST' &&
          (init.headers as Record<string, string>)['X-Idempotency-Key'] ===
            'ocr-test-key',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/admin/reports/v2') && init?.method === 'GET',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/admin/reports/17/dismiss') &&
          init?.method === 'PATCH',
      ),
    ).toBe(true);
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).includes('/admin/posts/18') && init?.method === 'DELETE',
      ),
    ).toBe(true);
  });
});
