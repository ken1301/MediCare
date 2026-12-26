import React, { useMemo, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Circle, Line, Polyline, Svg } from 'react-native-svg';
import type { GrowthChartPoint } from '../api/growth';
import {
  buildChartModel,
  describePoint,
  describeTrend,
  formatMetricValue,
  METRIC_LABELS,
  nearestPoint,
  type ChartPoint,
  type GrowthMetric,
} from '../screens/growthChartModel';
import { displayIsoDate } from '../screens/localCalendarDate';
import {
  cardSurface,
  controlSize,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const METRICS: GrowthMetric[] = ['weight', 'height', 'bmi'];
const PLOT_HEIGHT = 180;
const PLOT_PADDING = 16;
const TOUCH = controlSize.touch;
const MIN_DOT_SPACING = 18;

export function GrowthTrendChart({
  colors,
  points,
  anomalousDates,
}: {
  colors: MediCareColors;
  points: GrowthChartPoint[];
  anomalousDates: Set<string>;
}) {
  const [metric, setMetric] = useState<GrowthMetric>('weight');
  const [selectedDate, setSelectedDate] = useState<string | null>(null);
  const [width, setWidth] = useState(0);

  const model = useMemo(
    () =>
      buildChartModel(points, metric, anomalousDates, {
        width: Math.max(width, PLOT_PADDING * 2 + 1),
        height: PLOT_HEIGHT,
        padding: PLOT_PADDING,
      }),
    [points, metric, anomalousDates, width],
  );
  const selected =
    model?.points.find(point => point.recordDate === selectedDate) ?? null;
  const spacingPx =
    model && model.points.length > 1
      ? model.points[1].x - model.points[0].x
      : Infinity;
  // Dense series read as a line; keep only the dots that carry meaning.
  const showDot = (point: ChartPoint) =>
    spacingPx >= MIN_DOT_SPACING ||
    point === selected ||
    point.anomalous ||
    point === model?.points[model.points.length - 1];

  function chooseMetric(next: GrowthMetric) {
    setMetric(next);
    setSelectedDate(null);
  }

  return (
    <View style={[styles.card, cardSurface(colors)]}>
      <Text style={[styles.title, { color: colors.text }]}>Xu hướng</Text>
      <View style={styles.metrics}>
        {METRICS.map(item => {
          const active = item === metric;
          return (
            <Pressable
              key={item}
              accessibilityRole="button"
              accessibilityLabel={`Xem biểu đồ ${METRIC_LABELS[item].name}`}
              accessibilityState={{ selected: active }}
              onPress={() => chooseMetric(item)}
              style={[
                styles.metric,
                {
                  backgroundColor: active ? colors.primary : colors.surfaceLow,
                },
              ]}
            >
              <Text
                style={[
                  styles.metricText,
                  { color: active ? colors.onPrimary : colors.text },
                ]}
              >
                {METRIC_LABELS[item].name}
              </Text>
            </Pressable>
          );
        })}
      </View>
      {!model ? (
        <Text style={[styles.hint, { color: colors.textSecondary }]}>
          Cần ít nhất 2 lần đo để vẽ xu hướng
        </Text>
      ) : (
        <>
          <Text style={[styles.axis, { color: colors.textSecondary }]}>
            {formatMetricValue(model.max, metric)}
          </Text>
          <Pressable
            testID="growth-chart-plot"
            accessibilityLabel={describeTrend(model, metric)}
            accessibilityHint="Danh sách bên dưới có số liệu từng lần đo"
            onLayout={event => setWidth(event.nativeEvent.layout.width)}
            onPress={event =>
              setSelectedDate(
                nearestPoint(model, event.nativeEvent.locationX).recordDate,
              )
            }
            style={styles.plot}
          >
            {width > 0 ? (
              <Svg width={width} height={PLOT_HEIGHT}>
                <Line
                  x1={PLOT_PADDING}
                  x2={width - PLOT_PADDING}
                  y1={PLOT_HEIGHT - PLOT_PADDING}
                  y2={PLOT_HEIGHT - PLOT_PADDING}
                  stroke={colors.outline}
                  strokeWidth={1}
                />
                <Polyline
                  points={model.points.map(p => `${p.x},${p.y}`).join(' ')}
                  fill="none"
                  stroke={colors.primary}
                  strokeWidth={3}
                  strokeLinejoin="round"
                  strokeLinecap="round"
                />
                {model.points.filter(showDot).map(point => (
                  <Circle
                    key={`${point.recordDate}-${point.x}`}
                    cx={point.x}
                    cy={point.y}
                    r={point === selected ? 7 : 5}
                    fill={point.anomalous ? colors.warning : colors.primary}
                    stroke={colors.surface}
                    strokeWidth={2}
                  />
                ))}
              </Svg>
            ) : null}
          </Pressable>
          {model.min !== model.max ? (
            <Text style={[styles.axis, { color: colors.textSecondary }]}>
              {formatMetricValue(model.min, metric)}
            </Text>
          ) : null}
          <View style={styles.axisRow}>
            <Text style={[styles.axis, { color: colors.textSecondary }]}>
              {displayIsoDate(model.points[0].recordDate)}
            </Text>
            <Text style={[styles.axis, { color: colors.textSecondary }]}>
              {displayIsoDate(model.points[model.points.length - 1].recordDate)}
            </Text>
          </View>
          <Text style={[styles.detail, { color: colors.text }]}>
            {selected
              ? describePoint(selected, metric)
              : 'Chạm vào một điểm để xem chi tiết'}
          </Text>
        </>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderRadius: radius.card, padding: spacing.md, gap: spacing.sm },
  title: typography.section,
  metrics: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  metric: {
    minHeight: TOUCH,
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    justifyContent: 'center',
  },
  metricText: typography.label,
  hint: typography.bodySmall,
  plot: { height: PLOT_HEIGHT, width: '100%' },
  axisRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  axis: typography.overline,
  detail: typography.bodySmall,
});
