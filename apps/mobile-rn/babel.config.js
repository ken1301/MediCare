module.exports = {
  presets: ['module:@react-native/babel-preset'],
  plugins: [
    [
      'transform-inline-environment-variables',
      {
        include: [
          'RN_API_BASE_URL',
          'RN_API_TIMEOUT_MS',
          'RN_GOOGLE_WEB_CLIENT_ID',
          'RN_FEATURE_OCR_ENABLED',
          'RN_FEATURE_OCR_GROUP_MODEL_ENABLED',
          'RN_FEATURE_AI_CHAT_ENABLED',
          'RN_FEATURE_AI_AGENT_ENABLED',
        ],
      },
    ],
  ],
};
