import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Text } from 'react-native';
import { GrowthTrendChart } from '../src/components/GrowthTrendChart';
import { getColors } from '../src/theme/tokens';
import type { GrowthChartPoint } from '../src/api/growth';

const colors = getColors('light');

const points: GrowthChartPoint[] = [
  { recordDate: '2026-08-01', weightKg: 12.1, heightCm: 88, bmi: 15.6 },
  { recordDate: '2026-09-01', weightKg: 13, heightCm: 89.5, bmi: 16.2 },
  {
    recordDate: '2026-11-12',
    weightKg: 14.2,
    heightCm: 91,
    bmi: 17.1,
    weightPercentile: 55,
  },
];

async function render(data: GrowthChartPoint[]) {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <GrowthTrendChart
        colors={colors}
        points={data}
        anomalousDates={new Set()}
      />,
    );
  });
  const plot = renderer!.root.findAll(
    node => node.props.testID === 'growth-chart-plot',
  );
  if (plot.length > 0) {
    await ReactTestRenderer.act(async () => {
      plot[0].props.onLayout({ nativeEvent: { layout: { width: 320 } } });
    });
  }
  return renderer!;
}

function texts(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => [node.props.children].flat().join(''));
}

function trendLabel(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root.findByProps({ testID: 'growth-chart-plot' }).props
    .accessibilityLabel as string;
}

function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  accessibilityLabel: string,
) {
  return ReactTestRenderer.act(async () => {
    renderer.root
      .findAll(
        node =>
          node.props.accessibilityLabel === accessibilityLabel &&
          typeof node.props.onPress === 'function',
      )[0]
      .props.onPress();
  });
}

function tapPlot(
  renderer: ReactTestRenderer.ReactTestRenderer,
  locationX: number,
) {
  return ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ testID: 'growth-chart-plot' })
      .props.onPress({ nativeEvent: { locationX } });
  });
}

describe('GrowthTrendChart', () => {
  it('shows the weight line by default', async () => {
    const renderer = await render(points);

    expect(trendLabel(renderer)).toBe(
      'Cân nặng tăng từ 12,1 kg lên 14,2 kg trong 3 lần đo',
    );
  });

  it('switches metric', async () => {
    const renderer = await render(points);

    await press(renderer, 'Xem biểu đồ Chiều cao');

    expect(trendLabel(renderer)).toMatch(/^Chiều cao tăng từ 88 cm/);
    const button = renderer.root.findAll(
      node =>
        node.props.accessibilityLabel === 'Xem biểu đồ Chiều cao' &&
        node.props.accessibilityState,
    )[0];
    expect(button.props.accessibilityState.selected).toBe(true);
  });

  it('shows details for a tapped point', async () => {
    const renderer = await render(points);

    await tapPlot(renderer, 310);

    expect(texts(renderer)).toContain('12/11/2026 · 14,2 kg · P55');
  });

  it('clears the selection on metric change', async () => {
    const renderer = await render(points);

    await tapPlot(renderer, 310);
    await press(renderer, 'Xem biểu đồ BMI');

    expect(texts(renderer)).not.toContain('12/11/2026 · 14,2 kg · P55');
  });

  it('shows one value label when the line is flat', async () => {
    const renderer = await render([
      { recordDate: '2026-08-01', weightKg: 19, heightCm: 110 },
      { recordDate: '2026-09-01', weightKg: 19, heightCm: 110 },
    ]);

    expect(texts(renderer).filter(text => text === '19 kg')).toHaveLength(1);
  });

  it('asks for more measurements below two points', async () => {
    const renderer = await render(points.slice(0, 1));

    expect(texts(renderer)).toContain('Cần ít nhất 2 lần đo để vẽ xu hướng');
    expect(
      renderer.root.findAll(node => node.props.testID === 'growth-chart-plot'),
    ).toHaveLength(0);
  });
});
