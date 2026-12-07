import { fonts } from '../src/theme/tokens';

// Jest runs on Node; the RN tsconfig has no Node types, so describe the bit used.
declare const __dirname: string;
const fs: {
  existsSync(file: string): boolean;
  readFileSync(file: string, encoding: 'utf8'): string;
} = require('fs');

const root = `${__dirname}/..`;
const read = (file: string) => fs.readFileSync(`${root}/${file}`, 'utf8');

/**
 * iOS has no build on the Windows dev machine, so check by hand what Xcode
 * needs: every family the app asks for is bundled, listed and registered.
 */
describe('iOS font bundling', () => {
  const plist = read('ios/MediCareRN/Info.plist');
  const project = read('ios/MediCareRN.xcodeproj/project.pbxproj');

  it.each(Object.values(fonts))('%s ships with the iOS app', family => {
    const file = `${family}.ttf`;
    expect(fs.existsSync(`${root}/ios/MediCareRN/Fonts/${file}`)).toBe(true);
    expect(plist).toContain(`<string>${file}</string>`);
    expect(project).toContain(`/* ${file} in Resources */,`);
    expect(project).toContain(`path = MediCareRN/Fonts/${file};`);
  });
});
