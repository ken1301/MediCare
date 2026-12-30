import React from 'react';
import { Circle, G, Line, Path, Rect, Svg } from 'react-native-svg';

type GlyphName =
  | 'home'
  | 'family'
  | 'community'
  | 'messages'
  | 'profile'
  | 'bell'
  | 'sun'
  | 'medicine'
  | 'calendar'
  | 'clock'
  | 'vaccine'
  | 'growth'
  | 'logout'
  | 'lock'
  | 'eye'
  | 'mail'
  | 'arrowRight'
  | 'arrowLeft'
  | 'chevronDown'
  | 'check'
  | 'plus'
  | 'scan'
  | 'heart'
  | 'heartOutline'
  | 'chart'
  | 'shield'
  | 'flag'
  | 'search'
  | 'dot'
  | 'more'
  | 'list'
  | 'book'
  | 'warning'
  | 'thumbUp'
  | 'thumbDown';

type IconProps = {
  color: string;
  strokeWidth: number;
};

export function Glyph({
  name,
  color,
  size = 24,
}: {
  name: GlyphName;
  color: string;
  size?: number;
}) {
  const iconProps: IconProps = { color, strokeWidth: 1.8 };

  return (
    <Svg
      accessibilityElementsHidden
      accessible={false}
      height={size}
      importantForAccessibility="no"
      pointerEvents="none"
      viewBox="0 0 24 24"
      width={size}
    >
      {renderGlyph(name, iconProps)}
    </Svg>
  );
}

function thumb(props: IconProps) {
  return (
    <Path
      d="M7.5 10.5 11 3.6a1.9 1.9 0 0 1 3.5 1.3L13.6 9h5.1a2 2 0 0 1 2 2.4l-1.3 6.8a2 2 0 0 1-2 1.6H7.5V10.5ZM3.5 10.5h4v9.3h-4z"
      fill="none"
      stroke={props.color}
      strokeLinecap="round"
      strokeLinejoin="round"
      strokeWidth={props.strokeWidth}
    />
  );
}

function renderGlyph(name: GlyphName, props: IconProps) {
  switch (name) {
    case 'thumbUp':
      return thumb(props);
    case 'thumbDown':
      return <G transform="rotate(180 12 12)">{thumb(props)}</G>;
    case 'chart':
      return (
        <>
          <Path
            d="M4 19.5h16"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="m5 15 4-4 3 2 6-7"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
          <Circle cx="5" cy="15" fill={props.color} r="1.3" />
          <Circle cx="9" cy="11" fill={props.color} r="1.3" />
          <Circle cx="12" cy="13" fill={props.color} r="1.3" />
          <Circle cx="18" cy="6" fill={props.color} r="1.3" />
        </>
      );
    case 'shield':
      return (
        <>
          <Path
            d="M12 2.7 19 5v6c0 4.6-2.7 7.6-7 10.3C7.7 18.6 5 15.6 5 11V5l7-2.3Z"
            fill="none"
            stroke={props.color}
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="m9 11.8 2 2 4-4"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'flag':
      return (
        <>
          <Path
            d="M5 21V4m0 1c3-2 5 2 8 0s5-1 6 0v11c-3-1-4-2-7 0s-5-2-7 0"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'search':
      return (
        <>
          <Circle
            cx="10.5"
            cy="10.5"
            r="6.5"
            fill="none"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="m15.5 15.5 5 5"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'home':
      return (
        <Path
          d="M3.5 10.5 12 3.8l8.5 6.7v9.2a1 1 0 0 1-1 1H4.5a1 1 0 0 1-1-1v-9.2Z"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'family':
      return (
        <>
          <Circle
            cx="8"
            cy="8"
            fill="none"
            r="2.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Circle
            cx="16"
            cy="8"
            fill="none"
            r="2.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="M3.8 19.5c.4-3.1 2-5 4.2-5s3.8 1.9 4.2 5M11.8 19.5c.4-3.1 2-5 4.2-5s3.8 1.9 4.2 5"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'community':
      return (
        <>
          <Circle
            cx="12"
            cy="12"
            fill="none"
            r="8.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Circle
            cx="12"
            cy="12"
            fill="none"
            r="3"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="m12 3.5 2.2 5.3 5.3 2.2-5.3 2.2-2.2 5.3-2.2-5.3-5.3-2.2 5.3-2.2L12 3.5Z"
            fill="none"
            stroke={props.color}
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'messages':
      return (
        <Path
          d="M4 5.5h16v10H9l-4.5 3v-13Z"
          fill="none"
          stroke={props.color}
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'profile':
      return (
        <>
          <Circle
            cx="12"
            cy="8"
            fill="none"
            r="3"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="M5 20c.6-3.5 3-5.5 7-5.5s6.4 2 7 5.5"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'bell':
      return (
        <>
          <Path
            d="M5.5 17.5h13l-1.4-2.1v-4.1a5.1 5.1 0 0 0-10.2 0v4.1l-1.4 2.1Z"
            fill="none"
            stroke={props.color}
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="M10 20h4"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'sun':
      return (
        <>
          <Circle
            cx="12"
            cy="12"
            fill="none"
            r="3.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="12"
            x2="12"
            y1="2.5"
            y2="5"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="12"
            x2="12"
            y1="19"
            y2="21.5"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="2.5"
            x2="5"
            y1="12"
            y2="12"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="19"
            x2="21.5"
            y1="12"
            y2="12"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'medicine':
      return (
        <>
          <Rect
            fill="none"
            height="15"
            rx="3"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
            width="15"
            x="4.5"
            y="4.5"
          />
          <Line
            x1="12"
            x2="12"
            y1="8"
            y2="16"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="8"
            x2="16"
            y1="12"
            y2="12"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'calendar':
      return (
        <>
          <Rect
            fill="none"
            height="16"
            rx="2"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
            width="17"
            x="3.5"
            y="5"
          />
          <Line
            x1="3.5"
            x2="20.5"
            y1="9"
            y2="9"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="8"
            x2="8"
            y1="3"
            y2="7"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="16"
            x2="16"
            y1="3"
            y2="7"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'clock':
      return (
        <>
          <Circle
            cx="12"
            cy="12"
            fill="none"
            r="8.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="M12 7v5l3.5 2"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'vaccine':
      return (
        <>
          <Path
            d="m7 17 7.8-7.8M5 19l2-2m7.8-7.8 2-2m-5.8 9.6 2 2m-6.6-6.6 2 2M14.8 5.2l4 4"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="m9.2 14.8 4-4 2 2-4 4-2-2ZM17 3l4 4-2.2 2.2-4-4L17 3Z"
            fill="none"
            stroke={props.color}
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'growth':
      return (
        <>
          <Path
            d="M5 19 10 14l3 3 6-8"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="M15 9h4v4"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'logout':
      return (
        <>
          <Path
            d="M13 5H6.5a1.5 1.5 0 0 0-1.5 1.5v11A1.5 1.5 0 0 0 6.5 19H13"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Path
            d="M12 12h8m-3-3 3 3-3 3"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'lock':
      return (
        <>
          <Path
            d="M7 10V7a5 5 0 0 1 10 0v3"
            fill="none"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Rect
            fill="none"
            height="10"
            rx="1.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
            width="14"
            x="5"
            y="10"
          />
          <Circle cx="12" cy="15" fill={props.color} r="1" />
        </>
      );
    case 'eye':
      return (
        <>
          <Path
            d="M2.5 12s3.5-5 9.5-5 9.5 5 9.5 5-3.5 5-9.5 5-9.5-5-9.5-5Z"
            fill="none"
            stroke={props.color}
            strokeLinejoin="round"
            strokeWidth={props.strokeWidth}
          />
          <Circle
            cx="12"
            cy="12"
            fill="none"
            r="2.5"
            stroke={props.color}
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'mail':
      return (
        <Path
          d="M4 5.5h16v13H4v-13Zm.5 1 7.5 5.5 7.5-5.5"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'arrowLeft':
      return (
        <Path
          d="M20 12H5m5-5-5 5 5 5"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'arrowRight':
      return (
        <Path
          d="M4 12h15m-5-5 5 5-5 5"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'chevronDown':
      return (
        <Path
          d="m6 9 6 6 6-6"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'check':
      return (
        <Path
          d="m5 12.5 4.2 4.2L19 7"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'scan':
      return (
        <Path
          d="M4 8V5.5A1.5 1.5 0 0 1 5.5 4H8M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8M20 16v2.5a1.5 1.5 0 0 1-1.5 1.5H16M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16M8 9.5h8M8 14.5h5"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'plus':
      return (
        <>
          <Line
            x1="12"
            x2="12"
            y1="5"
            y2="19"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
          <Line
            x1="5"
            x2="19"
            y1="12"
            y2="12"
            stroke={props.color}
            strokeLinecap="round"
            strokeWidth={props.strokeWidth}
          />
        </>
      );
    case 'heart':
      return (
        <Path
          d="M12 20.2 4.7 13A4.5 4.5 0 0 1 11 6.5l1 1 1-1a4.5 4.5 0 0 1 6.3 6.5L12 20.2Z"
          fill={props.color}
          stroke={props.color}
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'heartOutline':
      return (
        <Path
          d="M12 20.2 4.7 13A4.5 4.5 0 0 1 11 6.5l1 1 1-1a4.5 4.5 0 0 1 6.3 6.5L12 20.2Z"
          fill="none"
          stroke={props.color}
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'dot':
      return <Circle cx="12" cy="12" fill={props.color} r="3" />;
    case 'more':
      return (
        <>
          <Circle cx="5" cy="12" fill={props.color} r="1.5" />
          <Circle cx="12" cy="12" fill={props.color} r="1.5" />
          <Circle cx="19" cy="12" fill={props.color} r="1.5" />
        </>
      );
    case 'list':
      return (
        <Path
          d="M4 6h16M4 12h16M4 18h10"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'book':
      return (
        <Path
          d="M12 6.5C10.5 5.3 8.3 4.5 4 4.5v13c4.3 0 6.5.8 8 2 1.5-1.2 3.7-2 8-2v-13c-4.3 0-6.5.8-8 2zM12 6.5v13"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
    case 'warning':
      return (
        <Path
          d="M12 4 2.8 19.5h18.4L12 4Zm0 6v4.5m0 2.5v.01"
          fill="none"
          stroke={props.color}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={props.strokeWidth}
        />
      );
  }
}
