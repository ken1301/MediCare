import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { KeyboardAvoidingView, Text } from 'react-native';
import {
  getConsultationMessages,
  provisionConsultationThread,
  ConsultationSocket,
  type ConsultationMessage,
} from '../src/api/consultation';
import { ConsultationScreen } from '../src/screens/ConsultationScreen';
import { getPatientBookings, type Booking } from '../src/api/booking';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/consultation', () => ({
  getConsultationMessages: jest.fn(),
  provisionConsultationThread: jest.fn(),
  ConsultationSocket: jest.fn().mockImplementation(() => ({
    connect: jest.fn(),
    disconnect: jest.fn(),
    send: jest.fn(() => true),
  })),
}));

jest.mock('../src/api/booking', () => ({
  getDoctorBookings: jest.fn().mockResolvedValue({ content: [] }),
  getPatientBookings: jest.fn().mockResolvedValue({ content: [] }),
}));

const colors = getColors('light');

function message(id: number): ConsultationMessage {
  return {
    id,
    threadId: 12,
    senderId: 1,
    senderName: 'Bệnh nhân thử',
    content: `Tin ${id}`,
    createdAt: new Date(2026, 0, 1, 0, id).toISOString(),
  };
}

function page(
  content: ConsultationMessage[],
  pageNumber: number,
  totalElements: number,
  totalPages: number,
) {
  return {
    content,
    page: pageNumber,
    size: 50,
    totalElements,
    totalPages,
    last: pageNumber + 1 === totalPages,
  };
}

async function renderScreen() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <ConsultationScreen
        accessToken="access-token"
        bookingId={203}
        colors={colors}
        currentUserId={1}
        role="USER"
        onBack={jest.fn()}
      />,
    );
    await Promise.resolve();
    await Promise.resolve();
  });
  return renderer;
}

async function renderDoctorScreen(booking: Booking) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <ConsultationScreen
        accessToken="access-token"
        booking={booking}
        bookingId={203}
        colors={colors}
        currentUserId={2}
        role="DOCTOR"
        onBack={jest.fn()}
      />,
    );
    await Promise.resolve();
    await Promise.resolve();
  });
  return renderer;
}

describe('consultation history', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (provisionConsultationThread as jest.Mock).mockResolvedValue({
      id: 12,
      bookingRequestId: 203,
      patientId: 1,
      patientFullName: 'Bệnh nhân thử',
      doctorId: 2,
      doctorFullName: 'Bác sĩ thử',
      status: 'CANCELLED',
      readOnly: true,
    });
  });

  it('opens expired consultation as read-only and does not create a socket', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(
      page([message(51)], 0, 1, 1),
    );

    const renderer = await renderScreen();

    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Gửi tin nhắn' }),
    ).toHaveLength(0);
    expect(ConsultationSocket).not.toHaveBeenCalled();
    expect(
      renderer.root.findAllByProps({ children: 'Chỉ xem' }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAllByProps({ children: 'Đang kết nối...' }),
    ).toHaveLength(0);
    expect(
      renderer.root.findAll(
        node => node.props.children === 'Lịch sử tư vấn ở chế độ chỉ xem.',
      ),
    ).not.toHaveLength(0);
  });

  it('wraps the consultation room so the keyboard does not cover it', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(
      page([message(51)], 0, 1, 1),
    );

    const renderer = await renderScreen();

    expect(renderer.root.findAllByType(KeyboardAvoidingView)).not.toHaveLength(
      0,
    );
  });

  it('shows the selected care profile and family in the consultation context', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(page([], 0, 0, 0));
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <ConsultationScreen
          accessToken="access-token"
          booking={{
            id: 203,
            patientId: 1,
            patientFullName: 'Người chăm sóc',
            doctorId: 2,
            doctorFullName: 'Bác sĩ thử',
            healthProfileId: 22,
            healthProfileName: 'Bé Na',
            familyName: 'Gia đình An',
            requestType: 'ONLINE_CHAT',
            status: 'ACTIVE',
            note: 'Đặt tư vấn',
          }}
          bookingId={203}
          colors={colors}
          role="USER"
          onBack={jest.fn()}
        />,
      );
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Ngữ cảnh cuộc tư vấn',
      }),
    ).toBeTruthy();
    const visibleText = renderer!.root
      .findAllByType(Text)
      .map(node => JSON.stringify(node.props.children))
      .join(' ');
    expect(visibleText).toContain('Bé Na');
    expect(visibleText).toContain('Gia đình An');
  });

  it('shows the booking contact separately from the care profile for doctors', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(page([], 0, 0, 0));
    const renderer = await renderDoctorScreen({
      id: 203,
      patientId: 1,
      patientFullName: 'Bé Na',
      contactFullName: 'Nguyễn An',
      doctorId: 2,
      doctorFullName: 'Bác sĩ thử',
      healthProfileId: 22,
      healthProfileName: 'Bé Na',
      requestType: 'ONLINE_CHAT',
      status: 'ACTIVE',
      note: 'Đặt tư vấn',
    });

    const context = renderer.root.findByProps({
      accessibilityLabel: 'Ngữ cảnh cuộc tư vấn',
    });
    const contactLabel = context
      .findAllByType(Text)
      .find(node =>
        JSON.stringify(node.props.children).includes('Người liên hệ'),
      );
    expect(contactLabel).toBeDefined();
    expect(JSON.stringify(contactLabel?.props.children)).toContain('Nguyễn An');
    expect(JSON.stringify(contactLabel?.props.children)).not.toContain('Bé Na');
    expect(context.props.accessibilityHint).toContain(
      'Hồ sơ được tư vấn: Bé Na',
    );
    expect(context.props.accessibilityHint).toContain(
      'Người liên hệ: Nguyễn An',
    );
  });

  it('does not use a legacy profile name as the contact when contact is absent', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(page([], 0, 0, 0));
    const renderer = await renderDoctorScreen({
      id: 203,
      patientId: 1,
      patientFullName: 'Bé Na',
      doctorId: 2,
      healthProfileId: 22,
      healthProfileName: 'Bé Na',
      requestType: 'ONLINE_CHAT',
      status: 'ACTIVE',
      note: 'Đặt tư vấn',
    });

    const context = renderer.root.findByProps({
      accessibilityLabel: 'Ngữ cảnh cuộc tư vấn',
    });
    const contactLabel = context
      .findAllByType(Text)
      .find(node =>
        JSON.stringify(node.props.children).includes('Người liên hệ'),
      );
    expect(contactLabel).toBeDefined();
    expect(JSON.stringify(contactLabel?.props.children)).toContain(
      'Chưa ghi nhận người liên hệ',
    );
    expect(JSON.stringify(contactLabel?.props.children)).not.toContain('Bé Na');
  });

  it('uses the legacy patient name when no care profile context exists', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(page([], 0, 0, 0));
    const renderer = await renderDoctorScreen({
      id: 203,
      patientId: 1,
      patientFullName: 'Nguyễn An',
      doctorId: 2,
      requestType: 'ONLINE_CHAT',
      status: 'ACTIVE',
      note: 'Đặt tư vấn',
    });

    const context = renderer.root.findByProps({
      accessibilityLabel: 'Ngữ cảnh cuộc tư vấn',
    });
    const contactLabel = context
      .findAllByType(Text)
      .find(node =>
        JSON.stringify(node.props.children).includes('Người liên hệ'),
      );
    expect(JSON.stringify(contactLabel?.props.children)).toContain('Nguyễn An');
  });

  it('finds the booking context when the inbox item is on a later booking page', async () => {
    (getConsultationMessages as jest.Mock).mockResolvedValue(page([], 0, 0, 0));
    (getPatientBookings as jest.Mock)
      .mockResolvedValueOnce({
        content: [{ id: 202 }],
        page: 0,
        totalPages: 2,
        last: false,
      })
      .mockResolvedValueOnce({
        content: [
          { id: 203, healthProfileName: 'Bé Na', familyName: 'Gia đình An' },
        ],
        page: 1,
        totalPages: 2,
        last: true,
      });
    const renderer = await renderScreen();
    expect(getPatientBookings).toHaveBeenCalledWith('access-token', 1);
    const visibleText = renderer.root
      .findAllByType(Text)
      .map(node => JSON.stringify(node.props.children))
      .join(' ');
    expect(visibleText).toContain('Bé Na');
    expect(visibleText).toContain('Gia đình An');
  });

  it('loads older message pages while keeping chronological display order', async () => {
    (getConsultationMessages as jest.Mock)
      .mockResolvedValueOnce(page([message(51), message(50)], 0, 4, 2))
      .mockResolvedValueOnce(page([message(49), message(48)], 1, 4, 2));

    const renderer = await renderScreen();
    const loadOlder = renderer.root.findByProps({
      accessibilityLabel: 'Tải tin nhắn cũ hơn',
    });
    await ReactTestRenderer.act(async () => {
      loadOlder.props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(getConsultationMessages).toHaveBeenLastCalledWith(
      'access-token',
      12,
      1,
    );
    const displayedMessages = Array.from(
      new Set(
        renderer.root
          .findAll(node => typeof node.props.children === 'string')
          .map(node => node.props.children as string)
          .filter(child => child.startsWith('Tin ')),
      ),
    );
    expect(displayedMessages).toEqual(['Tin 48', 'Tin 49', 'Tin 50', 'Tin 51']);
  });
});

describe('consultation connection', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    jest.useFakeTimers();
    (provisionConsultationThread as jest.Mock).mockResolvedValue({
      id: 12,
      bookingRequestId: 203,
      patientId: 1,
      doctorId: 2,
      status: 'ACTIVE',
      readOnly: false,
    });
    (getConsultationMessages as jest.Mock).mockResolvedValue(page([], 0, 0, 0));
  });
  afterEach(() => jest.useRealTimers());

  it('only offers completion to the doctor on a writable room', async () => {
    const patient = await renderScreen();
    const button = { accessibilityLabel: 'Hoàn tất tư vấn' };
    expect(patient.root.findAllByProps(button)).toHaveLength(0);
    const doctor = await renderDoctorScreen({ id: 203 } as Booking);
    expect(doctor.root.findByProps(button).props.disabled).toBe(false);
    (provisionConsultationThread as jest.Mock).mockResolvedValueOnce({
      id: 12,
      bookingRequestId: 203,
      doctorId: 2,
      status: 'COMPLETED',
      readOnly: true,
    });
    const history = await renderDoctorScreen({ id: 203 } as Booking);
    expect(history.root.findAllByProps(button)).toHaveLength(0);
  });

  it('preserves the draft on rejection and clears it only on a matching echo', async () => {
    const renderer = await renderScreen();
    const handlers = (ConsultationSocket as jest.Mock).mock.results[0].value
      .connect.mock.calls[0][2];
    const input = () =>
      renderer.root.findByProps({ accessibilityLabel: 'Nội dung tin nhắn' })
        .props;
    const send = () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Gửi tin nhắn' })
        .props.onPress();
    await ReactTestRenderer.act(async () => handlers.onConnected());
    await ReactTestRenderer.act(async () => input().onChangeText('Tin 5'));
    await ReactTestRenderer.act(async () => send());
    await ReactTestRenderer.act(async () => handlers.onError('Thử lại'));
    expect(input().value).toBe('Tin 5');
    await ReactTestRenderer.act(async () => send());
    await ReactTestRenderer.act(async () =>
      handlers.onMessage({ ...message(4), content: 'Tin 5', senderId: 2 }),
    );
    expect(input().value).toBe('Tin 5');
    await ReactTestRenderer.act(async () => handlers.onMessage(message(5)));
    expect(input().value).toBe('');
    await ReactTestRenderer.act(async () => renderer.unmount());
  });

  it('keeps retrying after a drop and offers to reconnect now', async () => {
    const renderer = await renderScreen();
    const sockets = () => (ConsultationSocket as jest.Mock).mock.results;
    const handlers = () =>
      sockets()[sockets().length - 1].value.connect.mock.calls[0][2];

    for (let attempt = 0; attempt < 7; attempt += 1) {
      await ReactTestRenderer.act(async () => {
        handlers().onDisconnected();
        jest.advanceTimersByTime(30000);
      });
    }
    expect(sockets().length).toBeGreaterThan(7);
    expect(
      renderer.root.findAll(
        node =>
          node.props.children ===
          'Chưa kết nối được phòng tư vấn. Ứng dụng vẫn tự thử lại.',
      ),
    ).not.toHaveLength(0);

    const before = sockets().length;
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Kết nối lại phòng tư vấn' })
        .props.onPress();
    });
    expect(sockets().length).toBe(before + 1);
    await ReactTestRenderer.act(async () => handlers().onConnected());
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Kết nối lại phòng tư vấn',
      }),
    ).toHaveLength(0);
  });

  it('greets the doctor with a doctor-side hint in an empty room', async () => {
    const renderer = await renderDoctorScreen({ id: 203 } as Booking);
    expect(
      renderer.root.findAll(
        node =>
          node.props.children ===
          'Gửi lời chào và hỏi thêm về tình trạng của người bệnh.',
      ),
    ).not.toHaveLength(0);
  });
});
