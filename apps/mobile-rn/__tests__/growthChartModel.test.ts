import {
  buildChartModel,
  describePoint,
  describeTrend,
  formatMetricValue,
  nearestPoint,
} from '../src/screens/growthChartModel';
import type { GrowthChartPoint } from '../src/api/growth';

const size = { width: 300, height: 180, padding: 20 };

function point(
  recordDate: string,
  weightKg: number,
  extra: Partial<GrowthChartPoint> = {},
): GrowthChartPoint {
  return { recordDate, weightKg, heightCm: 100, ...extra };
}

describe('growthChartModel', () => {
  it('sorts by date and maps x left to right', () => {
    const model = buildChartModel(
      [
        point('2026-10-01', 13),
        point('2026-08-01', 12),
        point('2026-12-01', 14),
      ],
      'weight',
      new Set(),
      size,
    )!;

    expect(model.points.map(p => p.recordDate)).toEqual([
      '2026-08-01',
      '2026-10-01',
      '2026-12-01',
    ]);
    expect(model.points[0].x).toBe(20);
    expect(model.points[2].x).toBe(280);
    expect(model.points[1].x).toBeGreaterThan(model.points[0].x);
  });

  it('places higher values higher on the chart', () => {
    const model = buildChartModel(
      [point('2026-08-01', 12), point('2026-09-01', 15)],
      'weight',
      new Set(),
      size,
    )!;

    expect(model.points[1].y).toBeLessThan(model.points[0].y);
    expect(model.min).toBe(12);
    expect(model.max).toBe(15);
  });

  it('keeps flat values centred without NaN', () => {
    const model = buildChartModel(
      [point('2026-08-01', 12), point('2026-09-01', 12)],
      'weight',
      new Set(),
      size,
    )!;

    expect(model.points.map(p => p.y)).toEqual([90, 90]);
  });

  it('skips points without the metric', () => {
    const model = buildChartModel(
      [
        point('2026-08-01', 12, { bmi: 17 }),
        point('2026-09-01', 12),
        point('2026-10-01', 12),
      ],
      'bmi',
      new Set(),
      size,
    );

    expect(model).toBeNull();
  });

  it('needs at least two measurements', () => {
    expect(
      buildChartModel([point('2026-08-01', 12)], 'weight', new Set(), size),
    ).toBeNull();
  });

  it('marks anomalous dates', () => {
    const model = buildChartModel(
      [point('2026-09-01', 12), point('2026-10-01', 18)],
      'weight',
      new Set(['2026-10-01']),
      size,
    )!;

    expect(model.points.map(p => p.anomalous)).toEqual([false, true]);
  });

  it('formats Vietnamese numbers', () => {
    expect(formatMetricValue(14.2, 'weight')).toBe('14,2 kg');
    expect(formatMetricValue(170, 'height')).toBe('170 cm');
    expect(formatMetricValue(18.43, 'bmi')).toBe('BMI 18,4');
  });

  it('describes a point and the trend', () => {
    const model = buildChartModel(
      [
        point('2026-07-01', 12.1),
        point('2026-08-01', 12.6),
        point('2026-09-01', 13.1),
        point('2026-10-01', 13.8),
        point('2026-11-12', 14.2, { weightPercentile: 55.4 }),
      ],
      'weight',
      new Set(),
      size,
    )!;

    expect(describePoint(model.points[4], 'weight')).toBe(
      '12/11/2026 · 14,2 kg · P55',
    );
    expect(describePoint(model.points[0], 'weight')).toBe(
      '01/07/2026 · 12,1 kg',
    );
    expect(describeTrend(model, 'weight')).toBe(
      'Cân nặng tăng từ 12,1 kg lên 14,2 kg trong 5 lần đo',
    );
  });

  it('describes falling and flat trends', () => {
    const falling = buildChartModel(
      [point('2026-08-01', 15), point('2026-09-01', 14.5)],
      'weight',
      new Set(),
      size,
    )!;
    const flat = buildChartModel(
      [point('2026-08-01', 12.1), point('2026-09-01', 12.1)],
      'weight',
      new Set(),
      size,
    )!;

    expect(describeTrend(falling, 'weight')).toBe(
      'Cân nặng giảm từ 15 kg xuống 14,5 kg trong 2 lần đo',
    );
    expect(describeTrend(flat, 'weight')).toBe(
      'Cân nặng giữ nguyên ở 12,1 kg trong 2 lần đo',
    );
  });
});

describe('nearestPoint', () => {
  it('picks the point closest to a touch on the x axis', () => {
    const model = buildChartModel(
      [
        point('2026-08-01', 12),
        point('2026-09-01', 13),
        point('2026-10-01', 14),
      ],
      'weight',
      new Set(),
      size,
    )!;

    expect(nearestPoint(model, 0).recordDate).toBe('2026-08-01');
    expect(nearestPoint(model, 160).recordDate).toBe('2026-09-01');
    expect(nearestPoint(model, 999).recordDate).toBe('2026-10-01');
  });
});
