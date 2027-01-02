const babelConfig = require('../babel.config.js');

describe('babel inline environment variables', () => {
  it('inlines every runtime feature flag read by src/config/runtime.ts', () => {
    const plugin = babelConfig.plugins.find(
      (entry: unknown) =>
        Array.isArray(entry) &&
        entry[0] === 'transform-inline-environment-variables',
    );
    expect(plugin).toBeDefined();
    expect(plugin[1].include).toEqual(
      expect.arrayContaining([
        'RN_FEATURE_OCR_ENABLED',
        'RN_FEATURE_OCR_GROUP_MODEL_ENABLED',
        'RN_FEATURE_AI_CHAT_ENABLED',
        'RN_FEATURE_AI_AGENT_ENABLED',
      ]),
    );
  });
});
