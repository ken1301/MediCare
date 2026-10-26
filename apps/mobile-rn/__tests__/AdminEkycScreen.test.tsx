import React from 'react';
import { Image } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { PickerShortcut } from '../src/components/PickerShortcut';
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

  it('requires scope, notes, and an explicit credential validity choice', async () => {
    (getPendingDoctorVerifications as jest.Mock)
      .mockResolvedValueOnce(page([pending]))
      .mockResolvedValueOnce(page([]));
    const renderer = await renderScreen();
    const approveButton = renderer.root.findByProps({
      accessibilityLabel: 'Phê duyệt',
    });
    await ReactTestRenderer.act(async () => approveButton.props.onPress());

    const submitButton = renderer.root.findByProps({
      accessibilityLabel: 'Xác nhận phê duyệt',
    });
    await ReactTestRenderer.act(async () => submitButton.props.onPress());
    expect(approveDoctorVerification).not.toHaveBeenCalled();
    expect(
      renderer.root.findAllByProps({
        children: 'Vui lòng nhập phạm vi đã xác minh.',
      }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        children: 'Vui lòng nhập ghi chú rà soát.',
      }),
    ).not.toHaveLength(0);

    const scopeInput = renderer.root.findByProps({
      accessibilityLabel: 'Phạm vi đã xác minh (bắt buộc)',
    });
    await ReactTestRenderer.act(async () =>
      scopeInput.props.onChangeText('  Nội khoa theo tài liệu  '),
    );
    await ReactTestRenderer.act(async () => submitButton.props.onPress());
    expect(approveDoctorVerification).not.toHaveBeenCalled();
    expect(
      renderer.root.findAllByProps({
        children: 'Vui lòng nhập ghi chú rà soát.',
      }),
    ).not.toHaveLength(0);

    const notesInput = renderer.root.findByProps({
      accessibilityLabel: 'Ghi chú rà soát (bắt buộc)',
    });
    await ReactTestRenderer.act(async () =>
      notesInput.props.onChangeText('  Đã rà soát tài liệu tải lên  '),
    );
    await ReactTestRenderer.act(async () => submitButton.props.onPress());
    expect(approveDoctorVerification).not.toHaveBeenCalled();
    expect(
      renderer.root.findAllByProps({
        children:
          'Chọn ngày hết hạn trên chứng chỉ hoặc xác nhận rõ chứng chỉ không có thời hạn.',
      }),
    ).not.toHaveLength(0);

    const noExpiryCheckbox = renderer.root.findByProps({
      accessibilityLabel: 'Xác nhận chứng chỉ không có thời hạn',
    });
    expect(noExpiryCheckbox.props.accessibilityRole).toBe('checkbox');
    expect(noExpiryCheckbox.props.accessibilityState).toEqual({
      checked: false,
    });
    await ReactTestRenderer.act(async () => noExpiryCheckbox.props.onPress());
    expect(
      renderer.root.findByProps({
        accessibilityLabel: 'Xác nhận chứng chỉ không có thời hạn',
      }).props.accessibilityState,
    ).toEqual({ checked: true });
    expect(renderer.root.findAllByType(PickerShortcut)).toHaveLength(0);
    await ReactTestRenderer.act(async () => submitButton.props.onPress());
    expect(approveDoctorVerification).not.toHaveBeenCalled();
    expect(
      renderer.root.findAllByProps({
        children: 'Vui lòng ghi căn cứ xác nhận chứng chỉ không có thời hạn.',
      }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({
          accessibilityLabel:
            'Căn cứ xác nhận chứng chỉ không thời hạn (bắt buộc)',
        })
        .props.onChangeText('Tài liệu ghi chứng chỉ có giá trị vô thời hạn'),
    );
    await ReactTestRenderer.act(async () => submitButton.props.onPress());
    expect(approveDoctorVerification).toHaveBeenCalledWith('admin-token', 17, {
      verifiedScope: 'Nội khoa theo tài liệu',
      reviewNotes: 'Đã rà soát tài liệu tải lên',
      credentialValidUntil: null,
      credentialNoExpiryConfirmed: true,
      credentialNoExpiryReason: 'Tài liệu ghi chứng chỉ có giá trị vô thời hạn',
    });
    expect(getPendingDoctorVerifications).toHaveBeenCalledTimes(2);
  });

  it('includes the credential expiry date selected through the date picker', async () => {
    const renderer = await renderScreen();
    const approveButton = renderer.root.findByProps({
      accessibilityLabel: 'Phê duyệt',
    });
    await ReactTestRenderer.act(async () => approveButton.props.onPress());

    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({
          accessibilityLabel: 'Phạm vi đã xác minh (bắt buộc)',
        })
        .props.onChangeText('Nội khoa'),
    );
    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Ghi chú rà soát (bắt buộc)' })
        .props.onChangeText('Rà soát tài liệu'),
    );
    await ReactTestRenderer.act(async () =>
      renderer.root.findByType(PickerShortcut).props.onChange('15/06/2030'),
    );
    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Xác nhận phê duyệt' })
        .props.onPress(),
    );

    expect(approveDoctorVerification).toHaveBeenCalledWith('admin-token', 17, {
      verifiedScope: 'Nội khoa',
      reviewNotes: 'Rà soát tài liệu',
      credentialValidUntil: '2030-06-15',
      credentialNoExpiryConfirmed: false,
      credentialNoExpiryReason: null,
    });
  });

  it('switches to verified doctors without a revoke side effect', async () => {
    const renderer = await renderScreen();
    const tab = renderer.root.findByProps({
      accessibilityLabel: 'Hồ sơ bác sĩ đã duyệt',
    });
    await ReactTestRenderer.act(async () => tab?.props.onPress());
    expect(getVerifiedDoctors).toHaveBeenCalledWith('admin-token', 0);
    expect(rejectDoctorVerification).not.toHaveBeenCalled();
    expect(revokeDoctorRights).not.toHaveBeenCalled();
  });
});
