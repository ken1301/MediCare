import React from 'react';
import {
  Keyboard,
  KeyboardAvoidingView,
  Modal,
  Platform,
  Text,
} from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getAdminUserAuditLogs,
  getAdminUsers,
  updateAdminUserRole,
  updateAdminUserStatus,
} from '../src/api/adminUsers';
import { AdminUsersScreen } from '../src/screens/AdminUsersScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/adminUsers', () => ({
  getAdminUserAuditLogs: jest.fn(),
  getAdminUsers: jest.fn(),
  updateAdminUserRole: jest.fn(),
  updateAdminUserStatus: jest.fn(),
}));

const colors = getColors('light');
const mounted: ReactTestRenderer.ReactTestRenderer[] = [];
const page = <T,>(content: T[], pageNumber = 0, last = true) => ({
  content,
  page: pageNumber,
  size: 20,
  totalElements: content.length,
  totalPages: last ? pageNumber + (content.length ? 1 : 0) : pageNumber + 2,
  last,
});
const user = {
  id: 12,
  email: 'jane@example.test',
  fullName: 'Jane Nguyen',
  role: 'USER',
  status: 'ACTIVE',
};

async function renderScreen(currentAdminId = 99) {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <AdminUsersScreen
        colors={colors}
        accessToken="admin-token"
        currentAdminId={currentAdminId}
        onBack={jest.fn()}
      />,
    );
  });
  mounted.push(renderer!);
  return renderer!;
}

describe('ADMIN user management screen', () => {
  beforeEach(() => {
    (getAdminUsers as jest.Mock).mockResolvedValue(page([user]));
    (getAdminUserAuditLogs as jest.Mock).mockResolvedValue(page([]));
    (updateAdminUserStatus as jest.Mock).mockResolvedValue({
      id: user.id,
      status: 'BANNED',
    });
    (updateAdminUserRole as jest.Mock).mockResolvedValue({
      id: user.id,
      role: 'ADMIN',
    });
  });

  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      for (const renderer of mounted.splice(0)) {
        renderer.unmount();
      }
    });
    jest.resetAllMocks();
    jest.restoreAllMocks();
  });

  it('loads paged users and requests the next page on demand', async () => {
    const nextUser = { ...user, id: 13, email: 'alex@example.test' };
    (getAdminUsers as jest.Mock)
      .mockResolvedValueOnce(page([user], 0, false))
      .mockResolvedValueOnce(page([nextUser], 1, true));

    const renderer = await renderScreen();
    expect(getAdminUsers).toHaveBeenNthCalledWith(1, 'admin-token', 0, 20, '');

    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải thêm' })
        .props.onPress();
    });
    expect(getAdminUsers).toHaveBeenNthCalledWith(2, 'admin-token', 1, 20, '');
    expect(
      renderer.root.findAllByProps({ children: 'alex@example.test' }),
    ).not.toHaveLength(0);
  });

  it('requires a nonblank reason before submitting a status change', async () => {
    const renderer = await renderScreen();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({
          accessibilityLabel: 'Khóa tài khoản của Jane Nguyen',
        })
        .props.onPress();
    });

    const confirm = renderer.root.findByProps({
      accessibilityLabel: 'Xác nhận thao tác quản trị',
    });
    expect(confirm.props.disabled).toBe(true);
    expect(updateAdminUserStatus).not.toHaveBeenCalled();

    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lý do thao tác bắt buộc' })
        .props.onChangeText('  Tài khoản vi phạm quy định  ');
    });
    await ReactTestRenderer.act(async () => confirm.props.onPress());

    expect(updateAdminUserStatus).toHaveBeenCalledWith(
      'admin-token',
      user.id,
      'BANNED',
      'Tài khoản vi phạm quy định',
    );
    expect(
      renderer.root.findAllByProps({
        children: 'Đã khóa tài khoản Jane Nguyen.',
      }),
    ).not.toHaveLength(0);
  });

  it('keeps Android role revocation available with the keyboard open and preserves the draft on Back', async () => {
    jest.replaceProperty(Platform, 'OS', 'android');
    const keyboardVisible = jest
      .spyOn(Keyboard, 'isVisible')
      .mockReturnValue(true);
    const dismissKeyboard = jest
      .spyOn(Keyboard, 'dismiss')
      .mockImplementation(() => {});
    const adminUser = { ...user, role: 'ADMIN' };
    (getAdminUsers as jest.Mock).mockResolvedValue(page([adminUser]));
    (updateAdminUserRole as jest.Mock).mockResolvedValue({
      id: adminUser.id,
      role: 'USER',
    });
    const renderer = await renderScreen();

    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({
          accessibilityLabel: 'Gỡ quyền quản trị cho Jane Nguyen',
        })
        .props.onPress();
    });

    expect(renderer.root.findByType(KeyboardAvoidingView).props.behavior).toBe(
      'padding',
    );
    const heading = renderer.root.findByProps({
      accessibilityRole: 'header',
      children: 'Gỡ quyền quản trị',
    });
    expect(heading.parent).not.toBe(
      renderer.root.findByProps({
        accessibilityLabel: 'Lý do thao tác bắt buộc',
      }).parent,
    );
    const reasonInput = renderer.root.findByProps({
      accessibilityLabel: 'Lý do thao tác bắt buộc',
    });
    await ReactTestRenderer.act(async () => {
      reasonInput.props.onChangeText('  Kết thúc nhiệm vụ quản trị  ');
    });

    const modal = renderer.root.findByType(Modal);
    await ReactTestRenderer.act(async () => modal.props.onRequestClose());
    expect(dismissKeyboard).toHaveBeenCalled();
    expect(renderer.root.findByType(Modal).props.visible).toBe(true);
    expect(
      renderer.root.findByProps({
        accessibilityLabel: 'Lý do thao tác bắt buộc',
      }).props.value,
    ).toBe('  Kết thúc nhiệm vụ quản trị  ');

    // Reopen the keyboard, then confirm while it is visible.
    keyboardVisible.mockReturnValue(true);
    const confirm = renderer.root.findByProps({
      accessibilityLabel: 'Xác nhận thao tác quản trị',
    });
    expect(confirm.props.accessibilityHint).toBe(
      'Gỡ quyền quản trị · Jane Nguyen',
    );
    await ReactTestRenderer.act(async () => {
      const press = confirm.props.onPress;
      await Promise.all([press(), press()]);
    });
    expect(updateAdminUserRole).toHaveBeenCalledTimes(1);
    expect(updateAdminUserRole).toHaveBeenCalledWith(
      'admin-token',
      adminUser.id,
      'USER',
      'Kết thúc nhiệm vụ quản trị',
    );
    expect(renderer.root.findByType(Modal).props.visible).toBe(false);
    expect(
      renderer.root.findAllByProps({
        children: 'Đã gỡ quyền quản trị của Jane Nguyen.',
      }),
    ).not.toHaveLength(0);
  });

  it('disables changes to the currently signed-in administrator', async () => {
    const currentAdmin = {
      id: 99,
      email: 'admin@example.test',
      fullName: 'Current Admin',
      role: 'ADMIN',
      status: 'ACTIVE',
    };
    (getAdminUsers as jest.Mock).mockResolvedValue(page([currentAdmin]));
    const renderer = await renderScreen(99);

    const lockButton = renderer.root.findByProps({
      accessibilityLabel: 'Khóa tài khoản của Current Admin',
    });
    const roleButton = renderer.root.findByProps({
      accessibilityLabel: 'Gỡ quyền quản trị cho Current Admin',
    });
    expect(lockButton.props.disabled).toBe(true);
    expect(roleButton.props.disabled).toBe(true);

    await ReactTestRenderer.act(async () => lockButton.props.onPress());
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Xác nhận thao tác quản trị',
      }),
    ).toHaveLength(0);
    expect(updateAdminUserStatus).not.toHaveBeenCalled();
    expect(updateAdminUserRole).not.toHaveBeenCalled();
  });

  it('loads the paged audit history when the audit tab is selected', async () => {
    (getAdminUserAuditLogs as jest.Mock).mockResolvedValue(
      page([
        {
          id: 4,
          action: 'USER_BANNED',
          actorName: 'Current Admin',
          targetUserName: 'Jane Nguyen',
          targetUserEmail: user.email,
          previousStatus: 'ACTIVE',
          newStatus: 'BANNED',
          reason: 'Tài khoản vi phạm quy định',
          createdAt: '2026-10-20T10:00:00Z',
        },
      ]),
    );
    const renderer = await renderScreen();

    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tab Lịch sử' })
        .props.onPress();
    });

    expect(getAdminUserAuditLogs).toHaveBeenCalledWith('admin-token', 0, 30);
    expect(
      renderer.root.findAllByProps({ children: 'Khóa tài khoản' }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAll(
        node =>
          node.type === Text &&
          (Array.isArray(node.props.children)
            ? node.props.children.includes('Tài khoản vi phạm quy định')
            : node.props.children === 'Tài khoản vi phạm quy định'),
      ),
    ).not.toHaveLength(0);
    const textOf = (node: ReactTestRenderer.ReactTestInstance) =>
      [node.props.children].flat(Infinity).join('');
    const statusLine = renderer.root
      .findAll(node => node.type === Text)
      .map(textOf)
      .find(text => text.startsWith('Trạng thái:'));
    expect(statusLine).toBe('Trạng thái: Đang hoạt động → Đã khóa');
  });

  it('shows a deleted account without lock or role actions', async () => {
    (getAdminUsers as jest.Mock).mockResolvedValue(
      page([
        {
          id: 30,
          email: 'deleted+30@invalid.medicare.local',
          fullName: 'Deleted user',
          role: 'USER',
          status: 'DELETED',
        },
      ]),
    );
    const renderer = await renderScreen();

    expect(
      renderer.root.findAllByProps({ children: 'Tài khoản đã xóa' }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAll(
        node =>
          typeof node.props.accessibilityLabel === 'string' &&
          /^(Mở khóa|Khóa|Cấp|Gỡ) /.test(node.props.accessibilityLabel),
      ),
    ).toHaveLength(0);
  });

  it('applies a name or email search submitted from the keyboard', async () => {
    const renderer = await renderScreen();
    const input = renderer.root.findByProps({
      accessibilityLabel: 'Tìm theo tên hoặc email',
    });
    await ReactTestRenderer.act(async () => {
      input.props.onChangeText('jane@example.test');
      input.props.onSubmitEditing();
    });

    expect(getAdminUsers).toHaveBeenLastCalledWith(
      'admin-token',
      0,
      20,
      'jane@example.test',
    );
  });
});
