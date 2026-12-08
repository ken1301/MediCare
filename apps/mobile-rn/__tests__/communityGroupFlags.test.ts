import { getGroupsForAdmin } from '../src/api/adminGroups';
import {
  getCommunityGroupPreview,
  getMyCommunityGroups,
  joinCommunityGroup,
} from '../src/api/community';

function respondWith(data: unknown) {
  jest.spyOn(globalThis, 'fetch').mockResolvedValue({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({ success: true, data }),
  } as Response);
}

const wireGroup = {
  id: 5,
  name: 'Dinh duong tre nho',
  memberCount: 1,
  joined: false,
  frozen: true,
  private: true,
};

afterEach(() => jest.restoreAllMocks());

describe('community group flags', () => {
  it('reads the frozen and private flags the server sends', async () => {
    respondWith({
      content: [wireGroup],
      page: 0,
      size: 30,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    const admin = await getGroupsForAdmin('token');
    expect(admin.content[0]).toMatchObject({ isFrozen: true, isPrivate: true });
    expect(admin.content[0]).not.toHaveProperty('frozen');

    const mine = await getMyCommunityGroups('token');
    expect(mine.content[0]).toMatchObject({ isFrozen: true, isPrivate: true });
  });

  it('normalises the preview and join responses', async () => {
    respondWith({ ...wireGroup, frozen: false, private: false });
    await expect(getCommunityGroupPreview('token', 5)).resolves.toMatchObject({
      isFrozen: false,
      isPrivate: false,
    });

    respondWith({ ...wireGroup, joined: true });
    await expect(joinCommunityGroup('token', 5)).resolves.toMatchObject({
      joined: true,
      isFrozen: true,
    });
  });
});
