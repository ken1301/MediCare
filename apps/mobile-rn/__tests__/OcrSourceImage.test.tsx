import React from 'react';
import { Image, Modal, StyleSheet } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { OcrSourceImage } from '../src/components/OcrSourceImage';
import { getColors } from '../src/theme/tokens';

type Renderer = ReactTestRenderer.ReactTestRenderer;

async function render() {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <OcrSourceImage
        colors={getColors('light')}
        uri="file:///cache/ocr/prescription_1.jpg"
      />,
    );
  });
  return renderer;
}

async function press(renderer: Renderer, accessibilityLabel: string) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByProps({ accessibilityLabel }).props.onPress();
  });
}

function modalOpen(renderer: Renderer) {
  return renderer.root.findAllByType(Modal).some(node => node.props.visible);
}

function zoomedWidth(renderer: Renderer) {
  const image = renderer.root
    .findAllByType(Image)
    .find(node => node.props.testID === 'ocr-source-full')!;
  return StyleSheet.flatten(image.props.style).width as number;
}

it('shows a thumbnail that opens the full photo', async () => {
  const renderer = await render();
  const thumb = renderer.root.findByProps({
    accessibilityLabel: 'Ảnh toa gốc, chạm để phóng to',
  });
  expect(thumb.props.accessibilityRole).toBe('imagebutton');
  expect(modalOpen(renderer)).toBe(false);

  await press(renderer, 'Ảnh toa gốc, chạm để phóng to');
  expect(modalOpen(renderer)).toBe(true);
});

it('double tap switches between 1x and 2x', async () => {
  const renderer = await render();
  await press(renderer, 'Ảnh toa gốc, chạm để phóng to');
  const normal = zoomedWidth(renderer);

  await press(renderer, 'Ảnh toa phóng to, chạm đôi để đổi cỡ');
  await press(renderer, 'Ảnh toa phóng to, chạm đôi để đổi cỡ');
  expect(zoomedWidth(renderer)).toBe(normal * 2);

  await press(renderer, 'Ảnh toa phóng to, chạm đôi để đổi cỡ');
  await press(renderer, 'Ảnh toa phóng to, chạm đôi để đổi cỡ');
  expect(zoomedWidth(renderer)).toBe(normal);
});

it('a single tap does not zoom', async () => {
  const renderer = await render();
  await press(renderer, 'Ảnh toa gốc, chạm để phóng to');
  const normal = zoomedWidth(renderer);
  const now = jest.spyOn(Date, 'now');
  now.mockReturnValue(1_000);
  await press(renderer, 'Ảnh toa phóng to, chạm đôi để đổi cỡ');
  now.mockReturnValue(1_500);
  await press(renderer, 'Ảnh toa phóng to, chạm đôi để đổi cỡ');
  now.mockRestore();
  expect(zoomedWidth(renderer)).toBe(normal);
});

it('closes the full photo', async () => {
  const renderer = await render();
  await press(renderer, 'Ảnh toa gốc, chạm để phóng to');
  await press(renderer, 'Đóng ảnh toa');
  expect(modalOpen(renderer)).toBe(false);
});

it('hides itself quietly when the photo can no longer be read', async () => {
  const renderer = await render();
  const [thumbnail] = renderer.root.findAllByType(Image);
  await ReactTestRenderer.act(async () => {
    thumbnail.props.onError({ nativeEvent: { error: 'gone' } });
  });
  expect(renderer.toJSON()).toBeNull();
});
