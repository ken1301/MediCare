import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { CareSwitcherSheet } from '../src/components/CareSwitcherSheet';
import { getColors } from '../src/theme/tokens';

const mockGetMyFamilies = jest.fn();
const mockGetFamilyDetail = jest.fn();
const mockGetHealthProfileById = jest.fn();

jest.mock('../src/api/family', () => ({
  getMyFamilies: (...args: unknown[]) => mockGetMyFamilies(...args),
  getFamilyDetail: (...args: unknown[]) => mockGetFamilyDetail(...args),
}));
jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: (...args: unknown[]) =>
    mockGetHealthProfileById(...args),
}));
jest.mock('react-native-safe-area-context', () => ({
  SafeAreaView: ({ children }: { children: React.ReactNode }) => children,
}));

const colors = getColors('light');

async function flush() {
  await new Promise<void>(resolve => setTimeout(resolve, 0));
  await Promise.resolve();
}

function textOf(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAll(node => typeof node.props.children === 'string')
    .map(node => node.props.children as string)
    .join(' | ');
}

describe('CareSwitcherSheet', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    mockGetMyFamilies.mockResolvedValue([
      { id: 1, name: 'Gia đình An', memberCount: 3, myRole: 'OWNER' },
      { id: 2, name: 'Gia đình ông bà', memberCount: 2, myRole: 'MEMBER' },
    ]);
    mockGetFamilyDetail.mockImplementation(async (_token: string, id: number) =>
      id === 1
        ? {
            id: 1,
            name: 'Gia đình An',
            members: [
              {
                id: 11,
                profileId: 100,
                user: { id: 7 },
                fullName: 'Chị Lan',
                role: 'OWNER',
                isEditable: true,
              },
              {
                profileId: 101,
                fullName: 'Bé Na',
                role: 'OTHER',
                isChild: true,
                isEditable: true,
              },
            ],
          }
        : {
            id: 2,
            name: 'Gia đình ông bà',
            members: [
              {
                id: 21,
                profileId: 200,
                user: { id: 9 },
                fullName: 'Ông Tư',
                role: 'OWNER',
                isEditable: false,
              },
            ],
          },
    );
  });

  async function render(onSelect = jest.fn(), onManageFamilies = jest.fn()) {
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <CareSwitcherSheet
          visible
          accessToken="token"
          colors={colors}
          sessionUserId={7}
          activeFamilyId={1}
          selectedProfileId={101}
          onSelect={onSelect}
          onClose={jest.fn()}
          onManageFamilies={onManageFamilies}
        />,
      );
      await flush();
    });
    return renderer;
  }

  it('groups people by family, marks the user and read-only profiles', async () => {
    const renderer = await render();
    const text = textOf(renderer);
    expect(text).toContain('Gia đình An');
    expect(text).toContain('Bạn là chủ hộ');
    expect(text).toContain('Gia đình ông bà');
    expect(text).toContain('Chị Lan (bạn)');
    expect(text).toContain('Chỉ xem');
    const selected = renderer.root.findByProps({
      accessibilityLabel: 'Bé Na, Gia đình An',
    });
    expect(selected.props.accessibilityState.checked).toBe(true);
  });

  it('stacks the create and join buttons when text is large', async () => {
    const dimensions = jest
      .spyOn(require('react-native'), 'useWindowDimensions')
      .mockReturnValue({ width: 412, height: 915, scale: 2.6, fontScale: 2 });
    const renderer = await render();
    const create = renderer.root.findByProps({
      accessibilityLabel: 'Tạo gia đình',
    });
    let row = create.parent;
    while (row && typeof row.type !== 'string') row = row.parent;
    while (
      row &&
      ![row.props.style].flat(2).some(st => st?.gap === 12 || st?.flexDirection)
    )
      row = row.parent;
    expect(
      [row!.props.style].flat(2).some(st => st?.flexDirection === 'column'),
    ).toBe(true);
    dimensions.mockRestore();
  });

  it('opens family management straight into create or join', async () => {
    const onManageFamilies = jest.fn();
    const renderer = await render(jest.fn(), onManageFamilies);
    for (const label of ['Tạo gia đình', 'Tham gia bằng mã']) {
      await ReactTestRenderer.act(async () => {
        renderer.root
          .findByProps({ accessibilityLabel: label })
          .props.onPress();
      });
    }
    expect(onManageFamilies.mock.calls).toEqual([['create'], ['join']]);
    expect(textOf(renderer)).toContain(
      'Quản lý thành viên và quyền: Tài khoản → Gia đình của tôi',
    );
  });

  it('switches family and person together after the server confirms access', async () => {
    mockGetHealthProfileById.mockResolvedValue({ id: 200, fullName: 'Ông Tư' });
    const onSelect = jest.fn();
    const renderer = await render(onSelect);
    const row = renderer.root.findByProps({
      accessibilityLabel: 'Ông Tư, Gia đình ông bà, chỉ xem',
    });
    await ReactTestRenderer.act(async () => {
      row.props.onPress();
      await flush();
    });
    expect(mockGetHealthProfileById).toHaveBeenCalledWith('token', 200, 2);
    expect(onSelect).toHaveBeenCalledWith(
      expect.objectContaining({
        profileId: 200,
        familyId: 2,
        canEdit: false,
        sessionUserId: 7,
      }),
    );
  });

  it('keeps the current person when the server refuses the profile', async () => {
    mockGetHealthProfileById.mockRejectedValue(new Error('Không có quyền.'));
    const onSelect = jest.fn();
    const renderer = await render(onSelect);
    const row = renderer.root.findByProps({
      accessibilityLabel: 'Ông Tư, Gia đình ông bà, chỉ xem',
    });
    await ReactTestRenderer.act(async () => {
      row.props.onPress();
      await flush();
    });
    expect(onSelect).not.toHaveBeenCalled();
    expect(textOf(renderer)).toContain('Không có quyền.');
  });
});
