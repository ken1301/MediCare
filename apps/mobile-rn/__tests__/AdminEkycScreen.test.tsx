import React from 'react';
import { Alert, Image } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  approveDoctorVerification,
  getPendingDoctorVerifications,
  getVerifiedDoctors,
  rejectDoctorVerification,
  revokeDoctorRights,
} from '../src/api/doctorVerification';
import { AdminEkycScreen } from '../src/screens/AdminEkycScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/doctorVerification', () => ({
  approveDoctorVerification: jest.fn(),
  getPendingDoctorVerifications: jest.fn(),
  getVerifiedDoctors: jest.fn(),
  rejectDoctorVerification: jest.fn(),
  revokeDoctorRights: jest.fn(),
}));

const colors = getColors('light');
const mounted: ReactTestRenderer.ReactTestRenderer[] = [];
const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 30,
  totalElements: content.length,
  totalPages: content.length ? 1 : 0,
  last: true,
});
const pending = {
  id: 17,
  userId: 7,
  userFullName: 'Bác sĩ thử nghiệm',
  userEmail: 'doctor@rn-local.example.test',
  certificationNumber: 'RN-CERT-001',
  specialty: 'Nội khoa',
  hospitalName: 'MediCare Local',
  documentUrl:
    'https://old-host.invalid/api/v1/media/files/doctor-verifications/7/2026/10/fixture.png',
  status: 'PENDING',
};

async function renderScreen() {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <AdminEkycScreen
        colors={colors}
        accessToken="admin-token"
        onBack={jest.fn()}
      />,
    );
  });
  mounted.push(renderer!);
  return renderer!;
}

describe('ADMIN eKYC screen', () => {
  beforeEach(() => {
    (getPendingDoctorVerifications as jest.Mock).mockResolvedValue(
      page([pending]),
    );
    (getVerifiedDoctors as jest.Mock).mockResolvedValue(page([]));
    (approveDoctorVerification as jest.Mock).mockResolvedValue({
      ...pending,
      status: 'APPROVED',
    });
  });

  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      for (const renderer of mounted.splice(0)) {
        renderer.unmount();
      }
    });
    jest.clearAllMocks();
  });

  it('shows pending data and loads private media through the device backend with ADMIN auth', async () => {
    const renderer = await renderScreen();
    expect(getPendingDoctorVerifications).toHaveBeenCalledWith(
      'admin-token',
      0,
    );
    expect(
      renderer.root.findAllByProps({ children: 'Bác sĩ thử nghiệm' }),
    ).not.toHaveLength(0);
    const image = renderer.root.findAllByType(Image)[0];
    expect(image.props.source).toEqual({
      uri: 'http://127.0.0.1:8080/api/v1/media/files/doctor-verifications/7/2026/10/fixture.png',
      headers: { Authorization: 'Bearer admin-token' },
    });
  });

  it('asks for confirmation before approving and refreshes pending records', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(jest.fn());
    (getPendingDoctorVerifications as jest.Mock)
      .mockResolvedValueOnce(page([pending]))
      .mockResolvedValueOnce(page([]));
    const renderer = await renderScreen();
    const button = renderer.root.findByProps({
      accessibilityLabel: 'Phê duyệt',
    });
    await ReactTestRenderer.act(async () => button?.props.onPress());
    expect(approveDoctorVerification).not.toHaveBeenCalled();
    const confirm = alert.mock.calls[0][2]?.find(
      action => action.text === 'Phê duyệt',
    );
    await ReactTestRenderer.act(async () => confirm?.onPress?.());
    expect(approveDoctorVerification).toHaveBeenCalledWith('admin-token', 17);
    expect(getPendingDoctorVerifications).toHaveBeenCalledTimes(2);
    alert.mockRestore();
  });

  it('switches to verified doctors without a revoke side effect', async () => {
    const renderer = await renderScreen();
    const tab = renderer.root.findByProps({
      accessibilityLabel: 'Bác sĩ đã xác thực',
    });
    await ReactTestRenderer.act(async () => tab?.props.onPress());
    expect(getVerifiedDoctors).toHaveBeenCalledWith('admin-token', 0);
    expect(rejectDoctorVerification).not.toHaveBeenCalled();
    expect(revokeDoctorRights).not.toHaveBeenCalled();
  });
});
