import { getDoctorPublicProfile } from '../src/api/booking';
import { requestJson } from '../src/api/http';

jest.mock('../src/api/http', () => ({ requestJson: jest.fn() }));

it.each([
  [{ verified: true }, true],
  [{ verified: false, isVerified: true }, false],
  [{ isVerified: true }, true],
  [{}, false],
])('maps public doctor verification %j to %s', async (wire, expected) => {
  jest
    .mocked(requestJson)
    .mockResolvedValue({ id: 8, fullName: 'Bác sĩ thử', ...wire });
  await expect(getDoctorPublicProfile('demo-token', 8)).resolves.toMatchObject({
    isVerified: expected,
  });
  expect(requestJson).toHaveBeenCalledWith('/doctors/8/profile', {
    accessToken: 'demo-token',
  });
});
