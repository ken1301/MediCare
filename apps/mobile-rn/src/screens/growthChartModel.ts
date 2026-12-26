import type { GrowthChartPoint } from '../api/growth';
import { displayIsoDate } from './localCalendarDate';

export type GrowthMetric = 'weight' | 'height' | 'bmi';

export const METRIC_LABELS: Record<
  GrowthMetric,
  { name: string; unit: string }
> = {
  weight: { name: 'Cân nặng', unit: 'kg' },
  height: { name: 'Chiều cao', unit: 'cm' },
  bmi: { name: 'BMI', unit: '' },
};

export type ChartPoint = {
  recordDate: string;
  value: number;
  percentile?: number;
  anomalous: boolean;
  x: number;
  y: number;
};

export type ChartModel = { points: ChartPoint[]; min: number; max: number };

type ChartSize = { width: number; height: number; padding: number };

function readMetric(point: GrowthChartPoint, metric: GrowthMetric) {
  switch (metric) {
    case 'weight':
      return { value: point.weightKg, percentile: point.weightPercentile };
    case 'height':
      return { value: point.heightCm, percentile: point.heightPercentile };
    case 'bmi':
      return { value: point.bmi, percentile: point.bmiPercentile };
  }
}

/** Points are spaced evenly in date order; returns null below two values. */
export function buildChartModel(
  points: GrowthChartPoint[],
  metric: GrowthMetric,
  anomalousDates: Set<string>,
  size: ChartSize,
): ChartModel | null {
  const values = [...points]
    .sort((first, second) => first.recordDate.localeCompare(second.recordDate))
    .map(point => ({ point, ...readMetric(point, metric) }))
    .filter(
      (entry): entry is typeof entry & { value: number } =>
        typeof entry.value === 'number' && Number.isFinite(entry.value),
    );
  if (values.length < 2) return null;

  const min = Math.min(...values.map(entry => entry.value));
  const max = Math.max(...values.map(entry => entry.value));
  const innerWidth = size.width - size.padding * 2;
  const innerHeight = size.height - size.padding * 2;
  const step = innerWidth / (values.length - 1);

  return {
    min,
    max,
    points: values.map((entry, index) => ({
      recordDate: entry.point.recordDate,
      value: entry.value,
      percentile: entry.percentile,
      anomalous: anomalousDates.has(entry.point.recordDate),
      x: size.padding + step * index,
      y:
        max === min
          ? size.height / 2
          : size.padding + ((max - entry.value) / (max - min)) * innerHeight,
    })),
  };
}

function formatNumber(value: number) {
  return value.toLocaleString('vi-VN', { maximumFractionDigits: 1 });
}

export function formatMetricValue(value: number, metric: GrowthMetric) {
  return metric === 'bmi'
    ? `BMI ${formatNumber(value)}`
    : `${formatNumber(value)} ${METRIC_LABELS[metric].unit}`;
}

export function describePoint(point: ChartPoint, metric: GrowthMetric) {
  const parts = [
    displayIsoDate(point.recordDate),
    formatMetricValue(point.value, metric),
  ];
  if (typeof point.percentile === 'number') {
    parts.push(`P${Math.round(point.percentile)}`);
  }
  return parts.join(' · ');
}

export function describeTrend(model: ChartModel, metric: GrowthMetric) {
  const first = model.points[0].value;
  const last = model.points[model.points.length - 1].value;
  const name = METRIC_LABELS[metric].name;
  const count = `trong ${model.points.length} lần đo`;
  if (first === last) {
    return `${name} giữ nguyên ở ${formatMetricValue(first, metric)} ${count}`;
  }
  const verb = last > first ? 'tăng từ' : 'giảm từ';
  const link = last > first ? 'lên' : 'xuống';
  return `${name} ${verb} ${formatMetricValue(
    first,
    metric,
  )} ${link} ${formatMetricValue(last, metric)} ${count}`;
}

/** The point whose x is closest to a touch, so dense charts stay tappable. */
export function nearestPoint(model: ChartModel, x: number): ChartPoint {
  return model.points.reduce((best, candidate) =>
    Math.abs(candidate.x - x) < Math.abs(best.x - x) ? candidate : best,
  );
}
