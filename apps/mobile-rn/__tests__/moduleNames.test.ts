import { getDefaultConfig } from 'metro-config';

const { execFileSync } = require('child_process');

/**
 * Metro tries .json before .ts, so `./name` silently loads name.json when both
 * exist, while Jest loads the TypeScript module.
 */
it('has no data file that shadows a module of the same name', async () => {
  const { sourceExts } = (await getDefaultConfig()).resolver;
  const files: string[] = execFileSync('git', ['ls-files', '-co', 'src'], {
    encoding: 'utf8',
  })
    .split('\n')
    .filter((file: string) =>
      sourceExts.includes(file.split('.').pop() as string),
    );
  const names = files.map(file => file.replace(/\.\w+$/, ''));
  expect(names.filter((name, i) => names.indexOf(name) !== i)).toEqual([]);
});
