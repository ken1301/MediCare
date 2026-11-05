import { requestJson } from '../src/api/http';
import {
  assignAppointmentMember,
  updateAppointment,
  updateAppointmentResultNotes,
} from '../src/api/appointment';
import { completeMedication, deleteMedication } from '../src/api/medication';

jest.mock('../src/api/http', () => ({ requestJson: jest.fn() }));

const requestJsonMock = requestJson as jest.Mock;

describe('appointment and medication mutation contracts', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    requestJsonMock.mockResolvedValue({ id: 1 });
  });

  it('updates an appointment including its scheduled time and notes', async () => {
    const body = {
      appointmentDate: '2030-01-01T09:00:00.000Z',
      notes: 'Bring previous results',
    };

    await updateAppointment('token', 17, body, 9);

    expect(requestJsonMock).toHaveBeenCalledWith('/appointments/17', {
      method: 'PUT',
      accessToken: 'token',
      body,
      familyId: 9,
    });
  });

  it('assigns an appointment to a health profile using the backend field name', async () => {
    await assignAppointmentMember('token', 17, 23, 9);

    expect(requestJsonMock).toHaveBeenCalledWith('/appointments/17/members', {
      method: 'POST',
      accessToken: 'token',
      body: { healthProfileId: 23 },
      familyId: 9,
    });
  });

  it('updates result notes through the dedicated backend route', async () => {
    await updateAppointmentResultNotes(
      'token',
      17,
      'Follow-up in two weeks',
      9,
    );

    expect(requestJsonMock).toHaveBeenCalledWith('/appointments/17/notes', {
      method: 'PUT',
      accessToken: 'token',
      body: { resultNotes: 'Follow-up in two weeks' },
      familyId: 9,
    });
  });

  it('completes a medication plan without a request body', async () => {
    await completeMedication('token', 31, 9);

    expect(requestJsonMock).toHaveBeenCalledWith('/medications/31/complete', {
      method: 'PUT',
      accessToken: 'token',
      familyId: 9,
    });
  });

  it('deletes a medication plan through the supported delete route', async () => {
    await deleteMedication('token', 31, 9);

    expect(requestJsonMock).toHaveBeenCalledWith('/medications/31', {
      method: 'DELETE',
      accessToken: 'token',
      familyId: 9,
    });
  });
});
