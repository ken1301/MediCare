import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { ActivityIndicator } from 'react-native';
import {
  getMyDoctorVerification,
  submitDoctorVerification,
  uploadDoctorVerificationDocument,
} from '../src/api/doctorVerification';
import { DoctorVerificationScreen } from '../src/screens/DoctorVerificationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/doctorVerification', () => ({
  getMyDoctorVerification: jest.fn(),
  submitDoctorVerification: jest.fn(),
  uploadDoctorVerificationDocument: jest.fn(),
}));

jest.mock('../src/native/documentPicker', () => ({
  pickDoctorVerificationDocument: jest.fn(),
}));

describe('DoctorVerificationScreen states', () => {
  afterEach(() => jest.clearAllMocks());

  it('shows a loading state while the verification status is pending', async () => {
    (getMyDoctorVerification as jest.Mock).mockReturnValue(
      new Promise(() => {}),
    );
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(() => {
      renderer = ReactTestRenderer.create(
        <DoctorVerificationScreen
          accessToken="access-token-test"
          colors={getColors('light')}
          onBack={jest.fn()}
        />,
      );
    });

    expect(renderer!.root.findAllByType(ActivityIndicator)).toHaveLength(1);
  });

  it('renders an empty editable form after a missing verification request', async () => {
    (getMyDoctorVerification as jest.Mock).mockResolvedValue(null);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <DoctorVerificationScreen
          accessToken="access-token-test"
          colors={getColors('light')}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Số chứng chỉ hành nghề',
      }),
    ).toBeDefined();
    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Gửi hồ sơ xác thực' }),
    ).toBeDefined();
    expect(submitDoctorVerification).not.toHaveBeenCalled();
    expect(uploadDoctorVerificationDocument).not.toHaveBeenCalled();
  });

  it('allows replacing evidence for a pending legacy request without a document', async () => {
    (getMyDoctorVerification as jest.Mock).mockResolvedValue({
      id: 12,
      certificationNumber: 'CERT-12',
      specialty: 'Pediatrics',
      hospitalName: 'Clinic',
      documentUrl: null,
      status: 'PENDING',
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <DoctorVerificationScreen
          accessToken="access-token-test"
          colors={getColors('light')}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Số chứng chỉ hành nghề',
      }).props.editable,
    ).toBe(true);
    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Chọn ảnh chứng chỉ hành nghề',
      }).props.disabled,
    ).toBe(false);
    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Gửi hồ sơ xác thực' })
        .props.disabled,
    ).toBe(false);
  });
});
