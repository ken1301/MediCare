import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  createGroupRequest,
  getMyGroupRequests,
} from '../src/api/groupRequests';
import { GroupRequestScreen } from '../src/screens/GroupRequestScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/groupRequests', () => ({
  createGroupRequest: jest.fn(),
  getMyGroupRequests: jest.fn(),
}));
const colors = getColors('light');
async function render() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <GroupRequestScreen
        accessToken="test-token"
        colors={colors}
        onBack={jest.fn()}
      />,
    );
  });
  return renderer;
}

beforeEach(() => {
  jest.clearAllMocks();
  (getMyGroupRequests as jest.Mock).mockResolvedValue({
    content: [],
    last: true,
  });
  (createGroupRequest as jest.Mock).mockResolvedValue({ id: 9 });
});

it('submits a complete doctor group proposal and prevents a second pending request', async () => {
  const renderer = await render();
  const set = async (label: string, value: string) =>
    ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({ accessibilityLabel: label })
        .props.onChangeText(value),
    );
  await set('Tên nhóm', 'Nội khoa cộng đồng');
  await set('Mô tả ngắn', 'Trao đổi kiến thức sức khỏe');
  await set('Chuyên khoa', 'Nội khoa');
  await set('Mục đích chi tiết', 'Chia sẻ kiến thức có kiểm duyệt');
  await ReactTestRenderer.act(async () =>
    renderer.root
      .findByProps({ accessibilityLabel: 'Gửi yêu cầu tạo nhóm' })
      .props.onPress(),
  );
  expect(createGroupRequest).toHaveBeenCalledWith(
    'test-token',
    expect.objectContaining({
      name: 'Nội khoa cộng đồng',
      groupType: 'SPECIALTY_PUBLIC',
    }),
  );

  (getMyGroupRequests as jest.Mock).mockResolvedValue({
    content: [
      {
        id: 10,
        name: 'Nội khoa cộng đồng',
        category: 'Nội khoa',
        groupType: 'SPECIALTY_PUBLIC',
        status: 'PENDING',
      },
    ],
    last: true,
  });
  await ReactTestRenderer.act(async () =>
    renderer.root
      .findByProps({ accessibilityLabel: 'Làm mới yêu cầu' })
      .props.onPress(),
  );
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Gửi yêu cầu tạo nhóm',
    }),
  ).toHaveLength(0);
});
