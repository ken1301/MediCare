import React from 'react';
import { Text } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { ChatFeedbackBar } from '../src/components/ChatFeedbackBar';
import { Glyph } from '../src/ui/Glyph';
import { getColors } from '../src/theme/tokens';

const colors = getColors('light');

async function render(onSubmit: jest.Mock) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <ChatFeedbackBar messageId={7} colors={colors} onSubmit={onSubmit} />,
    );
  });
  return renderer;
}

function pressable(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  return renderer.root.find(
    node =>
      node.props.accessibilityLabel === label &&
      typeof node.props.onPress === 'function',
  );
}

function hasLabel(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  return (
    renderer.root.findAll(
      node =>
        node.props.accessibilityLabel === label &&
        typeof node.props.onPress === 'function',
    ).length > 0
  );
}

function text(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat(Infinity)
    .filter(value => typeof value === 'string')
    .join(' ');
}

describe('ChatFeedbackBar', () => {
  it('sends a thumbs up and shows it as selected', async () => {
    const onSubmit = jest.fn().mockResolvedValue(undefined);
    const renderer = await render(onSubmit);

    await ReactTestRenderer.act(async () =>
      pressable(renderer, 'Câu trả lời hữu ích').props.onPress(),
    );

    expect(onSubmit).toHaveBeenCalledWith('UP', undefined);
    expect(
      pressable(renderer, 'Câu trả lời hữu ích').props.accessibilityState,
    ).toEqual(expect.objectContaining({ selected: true }));
  });

  it('asks why after a thumbs down and sends the chosen reason', async () => {
    const onSubmit = jest.fn().mockResolvedValue(undefined);
    const renderer = await render(onSubmit);

    await ReactTestRenderer.act(async () =>
      pressable(renderer, 'Câu trả lời chưa tốt').props.onPress(),
    );
    for (const reason of ['Sai thông tin', 'Không đúng ý', 'Khó hiểu', 'Khác', 'Bỏ qua']) {
      expect(hasLabel(renderer, reason)).toBe(true);
    }
    expect(onSubmit).not.toHaveBeenCalled();

    await ReactTestRenderer.act(async () =>
      pressable(renderer, 'Khó hiểu').props.onPress(),
    );

    expect(onSubmit).toHaveBeenCalledWith('DOWN', 'HARD_TO_UNDERSTAND');
    expect(hasLabel(renderer, 'Khó hiểu')).toBe(false);
  });

  it('sends a thumbs down without a reason when the user skips', async () => {
    const onSubmit = jest.fn().mockResolvedValue(undefined);
    const renderer = await render(onSubmit);

    await ReactTestRenderer.act(async () =>
      pressable(renderer, 'Câu trả lời chưa tốt').props.onPress(),
    );
    await ReactTestRenderer.act(async () =>
      pressable(renderer, 'Bỏ qua').props.onPress(),
    );

    expect(onSubmit).toHaveBeenCalledWith('DOWN', undefined);
  });

  it('goes back to unselected and says so when sending fails', async () => {
    const onSubmit = jest.fn().mockRejectedValue(new Error('offline'));
    const renderer = await render(onSubmit);

    await ReactTestRenderer.act(async () =>
      pressable(renderer, 'Câu trả lời hữu ích').props.onPress(),
    );

    expect(
      pressable(renderer, 'Câu trả lời hữu ích').props.accessibilityState,
    ).toEqual(expect.objectContaining({ selected: false }));
    expect(text(renderer)).toContain('Chưa gửi được đánh giá');
  });
});

describe('ChatFeedbackBar icons', () => {
  it('draws the thumbs with the shared Glyph icons, not emoji', async () => {
    const renderer = await render(jest.fn().mockResolvedValue(undefined));
    const names = renderer.root
      .findAllByType(Glyph)
      .map(node => node.props.name);

    expect(names).toEqual(['thumbUp', 'thumbDown']);
    expect(text(renderer)).not.toMatch(/👍|👎/u);
  });
});
