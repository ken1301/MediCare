import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getConsultationMessages,
  provisionConsultationThread,
  ConsultationSocket,
  type ConsultationMessage,
} from '../src/api/consultation';
import { ConsultationScreen } from '../src/screens/ConsultationScreen';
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
      renderer.root.findAll(
        node => node.props.children === 'Lịch sử tư vấn ở chế độ chỉ xem.',
      ),
    ).not.toHaveLength(0);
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
