import { getFamilyDetail, getMyFamilies } from '../src/api/family';
import { getHealthProfileById } from '../src/api/healthProfile';
import type { AuthSession } from '../src/api/auth';
import { restoreCareContext } from '../src/navigation/restoreCareContext';

jest.mock('../src/api/family', () => ({
  getFamilyDetail: jest.fn(),
  getMyFamilies: jest.fn(),
}));

jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: jest.fn(),
}));

const session: AuthSession = {
  accessToken: 'access-token',
  refreshToken: 'refresh-token',
  user: { id: 42, email: 'patient@example.test', role: 'USER' },
};

describe('restoreCareContext', () => {
  afterEach(() => jest.clearAllMocks());

  it('restores only a family and profile still authorized by the server', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 7, name: 'Family', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 7,
      name: 'Family',
      members: [
        {
          profileId: 99,
          fullName: 'Old profile name',
          role: 'CHILD',
          isEditable: true,
        },
      ],
    });
    (getHealthProfileById as jest.Mock).mockResolvedValue({
      id: 99,
      fullName: 'Current profile name',
    });

    await expect(
      restoreCareContext(session, { familyId: 7, profileId: 99 }),
    ).resolves.toEqual({
      familyId: 7,
      selectedCareProfile: {
        familyId: 7,
        familyName: 'Family',
        profileId: 99,
        sessionUserId: 42,
        fullName: 'Current profile name',
        canEdit: true,
      },
    });
    expect(getHealthProfileById).toHaveBeenCalledWith('access-token', 99, 7);
  });

  it('drops a family that is no longer in the current membership list', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([]);

    await expect(
      restoreCareContext(session, { familyId: 7, profileId: 99 }),
    ).resolves.toEqual({ familyId: null, selectedCareProfile: null });
    expect(getFamilyDetail).not.toHaveBeenCalled();
    expect(getHealthProfileById).not.toHaveBeenCalled();
  });

  it('keeps a verified family but falls back to self when profile access fails', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 7, name: 'Family', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 7,
      name: 'Family',
      members: [
        {
          profileId: 99,
          fullName: 'Dependent',
          role: 'CHILD',
          isEditable: true,
        },
      ],
    });
    (getHealthProfileById as jest.Mock).mockRejectedValue(
      new Error('profile access revoked'),
    );

    await expect(
      restoreCareContext(session, { familyId: 7, profileId: 99 }),
    ).resolves.toEqual({ familyId: 7, selectedCareProfile: null });
  });
});
