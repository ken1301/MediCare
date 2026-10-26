import {
  resolveCareProfile,
  selectionFromFamilyMember,
} from '../src/navigation/careProfile';
import type { AuthSession } from '../src/api/auth';

const session: AuthSession = {
  accessToken: 'test-token',
  refreshToken: 'test-refresh',
  profileId: 7,
  isProfileComplete: true,
  user: { id: 2, email: 'patient@example.test', fullName: 'Tôi', role: 'USER' },
};

describe('care profile authorization context', () => {
  it('accepts only a profile id returned by a family detail', () => {
    expect(
      selectionFromFamilyMember({ fullName: 'A', role: 'MEMBER' }, 5, 2),
    ).toBeNull();
    expect(
      selectionFromFamilyMember(
        { profileId: 12, fullName: 'Con', role: 'MEMBER', isEditable: true },
        5,
        2,
      ),
    ).toEqual({
      profileId: 12,
      fullName: 'Con',
      canEdit: true,
      familyId: 5,
      sessionUserId: 2,
    });
  });

  it('makes another adult read-only and resets on family or session change', () => {
    const selection = selectionFromFamilyMember(
      {
        profileId: 8,
        fullName: 'Người thân',
        role: 'MEMBER',
        isEditable: false,
      },
      5,
      2,
    );
    expect(resolveCareProfile(session, 5, selection)).toEqual({
      profileId: 8,
      fullName: 'Người thân',
      canEdit: false,
    });
    expect(resolveCareProfile(session, 6, selection).profileId).toBe(7);
    expect(
      resolveCareProfile(
        { ...session, user: { ...session.user, id: 3 } },
        5,
        selection,
      ).profileId,
    ).toBe(7);
  });
});
