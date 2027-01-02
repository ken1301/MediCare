import { prescriptionStore } from '../src/auth/session';
import { getHealthProfileById } from '../src/api/healthProfile';
import React from 'react';
import { Image } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { createMedication } from '../src/api/medication';
import { parseOcrText } from '../src/api/ocr';
import {
  scanPrescriptionText,
  type ScanResult,
} from '../src/native/ocrScanner';
import { PrescriptionMedicineCard } from '../src/components/PrescriptionCheckCard';
import { OcrScreen } from '../src/screens/OcrScreen';
import { todayLocalIsoDate } from '../src/screens/localCalendarDate';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/auth/session', () => ({ prescriptionStore: jest.fn() }));
jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: jest.fn(),
}));
jest.mock('../src/api/medication', () => ({ createMedication: jest.fn() }));
jest.mock('../src/api/ocr', () => ({ parseOcrText: jest.fn() }));
jest.mock('../src/native/ocrScanner', () => ({
  scanPrescriptionText: jest.fn(),
}));
jest.mock('../src/api/http', () => ({
  ApiError: class ApiError extends Error {},
}));

const SCAN = `Họ tên: Nguyễn Bé Na
1. Amoxicillin 250mg   20 viên
Ngày uống 2 lần, mỗi lần 1 viên, sau ăn
2. Vitamin D3 400IU
Nhỏ giọt
Dùng thuốc trong 5 ngày.`;

function scanResult(
  text = SCAN,
  overrides: Partial<ScanResult> = {},
): ScanResult {
  return {
    text,
    imageUri: null,
    lineCount: text.split('\n').length,
    meanConfidence: 0.98,
    blurScore: 200,
    ...overrides,
  };
}

type Renderer = ReactTestRenderer.ReactTestRenderer;

async function render(props: Partial<React.ComponentProps<typeof OcrScreen>>) {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <OcrScreen
        accessToken="t"
        colors={getColors('light')}
        profileId={7}
        familyId={3}
        profileName="Bé Na"
        onBack={jest.fn()}
        {...props}
      />,
    );
  });
  return renderer;
}

async function press(renderer: Renderer, accessibilityLabel: string) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findAllByProps({ accessibilityLabel })[0].props.onPress();
  });
}

const UNSURE = ', cần kiểm tra lại';

/** A field keeps its label; an unsure one only adds UNSURE to it. */
function input(renderer: Renderer, accessibilityLabel: string) {
  return renderer.root
    .findAll(
      node =>
        (node.props.accessibilityLabel === accessibilityLabel ||
          node.props.accessibilityLabel === accessibilityLabel + UNSURE) &&
        typeof node.props.onChangeText === 'function',
    )
    .at(-1)!;
}

async function change(
  renderer: Renderer,
  accessibilityLabel: string,
  text: string,
) {
  if (accessibilityLabel === 'Nội dung toa thuốc') {
    await openSource(renderer);
  }
  await ReactTestRenderer.act(async () => {
    input(renderer, accessibilityLabel).props.onChangeText(text);
  });
}

/** The recognised text sits behind a link before and after a scan. */
async function openSource(renderer: Renderer) {
  for (const label of ['Nhập chữ trên đơn', 'Đọc chưa đúng?']) {
    if (
      renderer.root.findAllByProps({ accessibilityLabel: label }).length > 0
    ) {
      await press(renderer, label);
    }
  }
}

/** The name of a medicine, whether its card is short or open. */
function nameOf(renderer: Renderer, number: number) {
  const card = renderer.root
    .findAllByType(PrescriptionMedicineCard)
    .find(node => node.props.number === number);
  return card
    ? card.props.name
    : input(renderer, `Tên thuốc (thuốc ${number})`).props.value;
}

function hasText(renderer: Renderer, text: string) {
  return renderer.root.findAllByType('Text' as never).some(node => {
    const children = ([] as unknown[]).concat(node.props.children);
    return children.join('').includes(text);
  });
}

const SAVE = (renderer: Renderer) =>
  renderer.root.findAll(node =>
    /^Lưu \d+ thuốc vào lịch$/.test(node.props.accessibilityLabel ?? ''),
  )[0]?.props.accessibilityLabel ?? 'no save button';

beforeEach(() => {
  jest.mocked(createMedication).mockReset();
  jest.mocked(parseOcrText).mockReset();
  jest.mocked(scanPrescriptionText).mockReset();
});

it('splits a scan into cards and blocks saving until each one is reviewed', async () => {
  jest.mocked(scanPrescriptionText).mockResolvedValue(scanResult());
  jest.mocked(createMedication).mockResolvedValue({} as never);
  const onDone = jest.fn();
  const renderer = await render({ onDone });

  await press(renderer, 'Chụp ảnh toa thuốc');
  expect(scanPrescriptionText).toHaveBeenCalledWith('camera');
  expect(nameOf(renderer, 1)).toBe('Amoxicillin 250mg');
  expect(nameOf(renderer, 2)).toBe('Vitamin D3 400IU');
  expect(hasText(renderer, 'Chưa đọc được số lần dùng')).toBe(true);
  // The mark sits on the frequency choices, where the user has to act.
  expect(
    renderer.root.findAll(
      node =>
        node.props.accessibilityLabel ===
        'Tần suất dùng (thuốc 2), cần kiểm tra lại',
    ).length,
  ).toBeGreaterThan(0);
  expect(
    renderer.root.findAll(
      node =>
        node.props.accessibilityLabel ===
        'Tần suất dùng (thuốc 1), cần kiểm tra lại',
    ),
  ).toHaveLength(0);

  // The vitamin has no readable frequency, so nothing is saved yet.
  await press(renderer, SAVE(renderer));
  expect(createMedication).not.toHaveBeenCalled();
  expect(hasText(renderer, 'Còn 1 thuốc cần sửa trước khi lưu')).toBe(true);
  expect(hasText(renderer, 'Chọn số lần dùng mỗi ngày.')).toBe(true);

  await press(renderer, 'Thuốc 2: 1 lần mỗi ngày');
  await change(renderer, 'Liều mỗi lần (thuốc 2)', '2 giọt');
  await change(renderer, 'Giờ nhắc uống (thuốc 2)', '9:00');
  await press(renderer, SAVE(renderer));

  const today = todayLocalIsoDate();
  expect(createMedication).toHaveBeenCalledTimes(2);
  expect(createMedication).toHaveBeenNthCalledWith(
    1,
    't',
    7,
    expect.objectContaining({
      medicineName: 'Amoxicillin 250mg',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
      startDate: today,
    }),
    3,
    expect.stringMatching(/^rn-ocr-/),
  );
  expect(createMedication).toHaveBeenNthCalledWith(
    2,
    't',
    7,
    expect.objectContaining({
      medicineName: 'Vitamin D3 400IU',
      dosage: '2 giọt',
      doseQuantity: undefined,
      frequency: 'ONCE_DAILY',
      timeSlots: ['09:00'],
    }),
    3,
    expect.stringMatching(/^rn-ocr-/),
  );
  expect(hasText(renderer, 'Đã thêm 2 thuốc vào lịch thuốc.')).toBe(true);
  // Explicitly false: Android keeps announcing "busy" when it turns undefined.
  expect(
    renderer.root.findAll(
      node =>
        node.props.accessibilityLabel === 'Xem lịch thuốc' &&
        node.props.accessibilityState !== undefined,
    )[0].props.accessibilityState.busy,
  ).toBe(false);
  await press(renderer, 'Xem lịch thuốc');
  expect(onDone).toHaveBeenCalledTimes(1);
});

it('lets the user drop a wrong card and add one the scan missed', async () => {
  jest.mocked(createMedication).mockResolvedValue({} as never);
  const renderer = await render({});

  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Tách danh sách thuốc');
  await press(renderer, 'Bỏ thuốc 2');
  await press(renderer, 'Thêm thuốc khác');
  await change(renderer, 'Tên thuốc (thuốc 2)', 'Siro ho');
  await press(renderer, 'Thuốc 2: dùng khi cần');
  await press(renderer, SAVE(renderer));

  expect(jest.mocked(createMedication).mock.calls.map(call => call[2])).toEqual(
    [
      expect.objectContaining({ medicineName: 'Amoxicillin 250mg' }),
      expect.objectContaining({
        medicineName: 'Siro ho',
        frequency: 'AS_NEEDED',
        timeSlots: undefined,
      }),
    ],
  );
});

it('keeps saved cards and retries only the one that failed', async () => {
  jest
    .mocked(createMedication)
    .mockResolvedValueOnce({} as never)
    .mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValueOnce({} as never);
  const renderer = await render({});

  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Tách danh sách thuốc');
  await press(renderer, 'Thuốc 2: 2 lần mỗi ngày');
  await press(renderer, SAVE(renderer));
  expect(hasText(renderer, 'Không lưu được "Vitamin D3 400IU"')).toBe(true);
  expect(hasText(renderer, 'Amoxicillin 250mg · Đã lưu')).toBe(true);

  await press(renderer, SAVE(renderer));
  expect(createMedication).toHaveBeenCalledTimes(3);
  const keys = jest.mocked(createMedication).mock.calls.map(call => call[4]);
  expect(keys[1]).toBeTruthy();
  expect(keys[1]).toBe(keys[2]);
  expect(keys[0]).not.toBe(keys[1]);
  expect(jest.mocked(createMedication).mock.calls[2][2].medicineName).toBe(
    'Vitamin D3 400IU',
  );
});

it('hides AI unless it is available, and sends no name when it is used', async () => {
  const offline = await render({});
  expect(
    offline.root.findAllByProps({ accessibilityLabel: 'Phân tích toa thuốc' }),
  ).toHaveLength(0);

  jest.mocked(parseOcrText).mockResolvedValue([
    {
      medicineName: 'Amoxicillin',
      frequency: 'TWICE_DAILY',
      frequencyRequiresReview: false,
    },
  ]);
  const renderer = await render({ aiAvailable: true });
  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Phân tích toa thuốc');
  expect(parseOcrText).not.toHaveBeenCalled();
  expect(hasText(renderer, 'Bạn cần đồng ý')).toBe(true);

  await press(renderer, 'Đồng ý cho phép AI xử lý dữ liệu y tế');
  await press(renderer, 'Phân tích toa thuốc');
  const sent = jest.mocked(parseOcrText).mock.calls[0][1];
  expect(sent.consentGiven).toBe(true);
  expect(sent.rawText).not.toContain('Nguyễn Bé Na');
  expect(sent.rawText).toContain('Amoxicillin 250mg');
  expect(nameOf(renderer, 1)).toBe('Amoxicillin');
});

it('offers the right spelling and warns about a shared ingredient', async () => {
  const renderer = await render({});
  await change(
    renderer,
    'Nội dung toa thuốc',
    `1. Amoxicllin 250mg
Ngày uống 2 lần, mỗi lần 1 viên
2. Panadol 500mg
Uống 1 viên khi sốt
3. Hapacol 250
Uống 1 gói khi sốt`,
  );
  await press(renderer, 'Tách danh sách thuốc');

  expect(hasText(renderer, 'Có phải Amoxicillin 250mg?')).toBe(true);
  await press(renderer, 'Đổi tên thuốc 1 thành Amoxicillin 250mg');
  expect(nameOf(renderer, 1)).toBe('Amoxicillin 250mg');
  expect(hasText(renderer, 'Có phải Amoxicillin 250mg?')).toBe(false);

  expect(hasText(renderer, 'Cùng hoạt chất paracetamol với thuốc 3.')).toBe(
    true,
  );
  expect(hasText(renderer, 'Cùng hoạt chất paracetamol với thuốc 2.')).toBe(
    true,
  );
});

it('lets the user mark a medicine as taken once a week', async () => {
  const renderer = await render({});
  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Tách danh sách thuốc');
  await press(renderer, 'Sửa thuốc 1: Amoxicillin 250mg');
  await press(renderer, 'Thuốc 1: mỗi tuần một lần');
  const selected = (accessibilityLabel: string) =>
    renderer.root.find(
      node =>
        node.props.accessibilityLabel === accessibilityLabel &&
        node.props.accessibilityState !== undefined,
    ).props.accessibilityState.selected;
  expect(selected('Thuốc 1: mỗi tuần một lần')).toBe(true);
  expect(selected('Thuốc 1: 2 lần mỗi ngày')).toBe(false);
});

it('rechecks access after restart and reuses only the interrupted line key', async () => {
  let vault: string | null = null;
  jest.mocked(prescriptionStore).mockReturnValue({
    load: async () => vault ?? undefined,
    save: async value => {
      vault = value;
    },
  });
  jest.mocked(getHealthProfileById).mockResolvedValue({ id: 7 } as never);
  jest
    .mocked(createMedication)
    .mockResolvedValueOnce({} as never)
    .mockRejectedValueOnce(new Error('response lost'))
    .mockResolvedValueOnce({} as never);
  const first = await render({ userId: 12 });
  await change(first, 'Nội dung toa thuốc', SCAN);
  await press(first, 'Tách danh sách thuốc');
  await press(first, 'Thuốc 2: 2 lần mỗi ngày');
  await press(first, SAVE(first));
  await ReactTestRenderer.act(async () => first.unmount());
  expect(vault).toBeTruthy();
  expect(vault).not.toContain('Nguyễn Bé Na');
  const next = await render({ userId: 12 });
  expect(getHealthProfileById).toHaveBeenCalledWith('t', 7, 3);
  expect(hasText(next, 'Amoxicillin 250mg · Đã lưu')).toBe(true);
  await press(next, SAVE(next));
  const calls = jest.mocked(createMedication).mock.calls;
  expect(calls).toHaveLength(3);
  expect(calls[2]).toEqual(calls[1]);
  expect(calls[2][4]).toBeTruthy();
  expect(vault).toBeNull();
  await ReactTestRenderer.act(async () => next.unmount());
});

describe('scan quality warning', () => {
  it('warns about a blurry scan and lets the user continue', async () => {
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(scanResult(SCAN, { blurScore: 20 }));
    const renderer = await render({});

    await press(renderer, 'Chụp ảnh toa thuốc');
    expect(hasText(renderer, 'Ảnh có vẻ bị mờ.')).toBe(true);
    expect(
      hasText(renderer, 'Đặt toa trên mặt phẳng, đủ sáng, chụp thẳng.'),
    ).toBe(true);
    expect(
      renderer.root.findAll(
        node => node.props.accessibilityLabel === 'Tên thuốc (thuốc 1)',
      ),
    ).toHaveLength(0);

    await press(renderer, 'Vẫn tiếp tục với ảnh này');
    expect(hasText(renderer, 'Ảnh có vẻ bị mờ.')).toBe(false);
    expect(nameOf(renderer, 1)).toBe('Amoxicillin 250mg');
  });

  it('retake scans again with the same source', async () => {
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValueOnce(scanResult(SCAN, { lineCount: 2 }))
      .mockResolvedValueOnce(scanResult());
    const renderer = await render({});

    await press(renderer, 'Chụp ảnh toa thuốc');
    expect(hasText(renderer, 'Đọc được quá ít chữ.')).toBe(true);

    await press(renderer, 'Chụp lại ảnh toa thuốc');
    expect(scanPrescriptionText).toHaveBeenCalledTimes(2);
    expect(scanPrescriptionText).toHaveBeenNthCalledWith(2, 'camera');
    expect(hasText(renderer, 'Đọc được quá ít chữ.')).toBe(false);
    expect(nameOf(renderer, 1)).toBe('Amoxicillin 250mg');
  });

  it('hides the cards of the previous photo while a warning waits', async () => {
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValueOnce(scanResult())
      .mockResolvedValueOnce(
        scanResult('1. Cefuroxim 250mg\n1 viên x 2 lần/ngày', {
          blurScore: 10,
        }),
      );
    const renderer = await render({});
    await press(renderer, 'Chụp ảnh toa thuốc');
    expect(nameOf(renderer, 1)).toBe('Amoxicillin 250mg');

    await openSource(renderer);
    await press(renderer, 'Chọn ảnh toa thuốc từ thư viện');
    expect(hasText(renderer, 'Ảnh có vẻ bị mờ.')).toBe(true);
    expect(
      renderer.root.findAll(
        node => node.props.accessibilityLabel === SAVE(renderer),
      ),
    ).toHaveLength(0);
    expect(hasText(renderer, 'Amoxicillin 250mg')).toBe(false);

    await press(renderer, 'Vẫn tiếp tục với ảnh này');
    expect(nameOf(renderer, 1)).toBe('Cefuroxim 250mg');
  });

  it('splitting the fixed text closes the warning and shows the cards', async () => {
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(scanResult(SCAN, { blurScore: 20 }));
    const renderer = await render({});

    await press(renderer, 'Chụp ảnh toa thuốc');
    expect(hasText(renderer, 'Ảnh có vẻ bị mờ.')).toBe(true);
    await change(
      renderer,
      'Nội dung toa thuốc',
      '1. Cefuroxim 250mg\n1 viên x 2 lần/ngày',
    );
    await press(renderer, 'Tách danh sách thuốc');

    expect(hasText(renderer, 'Ảnh có vẻ bị mờ.')).toBe(false);
    expect(nameOf(renderer, 1)).toBe('Cefuroxim 250mg');
  });

  it('names low confidence separately', async () => {
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(scanResult(SCAN, { meanConfidence: 0.4 }));
    const renderer = await render({});

    await press(renderer, 'Chọn ảnh toa thuốc từ thư viện');
    expect(hasText(renderer, 'Chữ trên ảnh khó đọc.')).toBe(true);
  });

  it('good scan shows cards directly', async () => {
    jest.mocked(scanPrescriptionText).mockResolvedValue(scanResult());
    const renderer = await render({});

    await press(renderer, 'Chụp ảnh toa thuốc');
    expect(hasText(renderer, 'Đặt toa trên mặt phẳng')).toBe(false);
    expect(nameOf(renderer, 1)).toBe('Amoxicillin 250mg');
  });
});

describe('fields to check again', () => {
  it('marks only the unsure field and clears the mark once edited', async () => {
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(
        scanResult(
          '1. Amoxicillin 250mg\nNgày uống 2 lần, dùng 5 ngày\nBác sĩ: A',
        ),
      );
    const renderer = await render({});
    await press(renderer, 'Chụp ảnh toa thuốc');

    const dose = () => input(renderer, 'Liều mỗi lần (thuốc 1)');
    expect(dose().props.accessibilityLabel).toBe(
      'Liều mỗi lần (thuốc 1)' + UNSURE,
    );
    expect(hasText(renderer, 'Kiểm tra lại')).toBe(true);
    expect(
      input(renderer, 'Tên thuốc (thuốc 1)').props.accessibilityLabel,
    ).toBe('Tên thuốc (thuốc 1)');
    expect(
      input(renderer, 'Số ngày dùng (thuốc 1)').props.accessibilityLabel,
    ).toBe('Số ngày dùng (thuốc 1)');

    await change(renderer, 'Liều mỗi lần (thuốc 1)', '1 viên');
    expect(dose().props.accessibilityLabel).toBe('Liều mỗi lần (thuốc 1)');
    expect(hasText(renderer, 'Kiểm tra lại')).toBe(false);
  });
});

describe('source photo on the review screen', () => {
  const PHOTO = 'file:///cache/ocr/prescription_1.jpg';
  const photoButtons = (renderer: Renderer) =>
    renderer.root.findAll(
      node =>
        node.props.accessibilityLabel === 'Ảnh toa gốc, chạm để phóng to' &&
        typeof node.props.onPress === 'function',
    );
  const savedDraft = (extra: object) =>
    JSON.stringify({
      batchId: 'rn-ocr-1-abc',
      items: [
        {
          key: 1,
          status: 'pending',
          draft: {
            medicineName: 'Amoxicillin 250mg',
            dosage: '1 viên',
            doseQuantity: 1,
            doseUnit: 'TABLET',
            timesPerDay: 2,
            asNeeded: false,
            timeSlots: ['08:00', '20:00'],
            durationDays: 5,
            notes: '',
            needsReview: false,
          },
        },
      ],
      date: todayLocalIsoDate(),
      nextKey: 2,
      ...extra,
    });
  function vaultWith(initial: string | null) {
    const box = { value: initial };
    jest.mocked(prescriptionStore).mockReturnValue({
      load: async () => box.value ?? undefined,
      save: async value => {
        box.value = value;
      },
    });
    jest.mocked(getHealthProfileById).mockResolvedValue({ id: 7 } as never);
    return box;
  }

  it('shows the scanned photo above the cards and keeps it in the draft', async () => {
    const box = vaultWith(null);
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(scanResult(SCAN, { imageUri: PHOTO }));
    const renderer = await render({ userId: 12 });

    await press(renderer, 'Chụp ảnh toa thuốc');
    expect(photoButtons(renderer)).toHaveLength(1);
    await ReactTestRenderer.act(
      () => new Promise(resolve => setTimeout(resolve, 300)),
    );
    expect(JSON.parse(box.value!).imageUri).toBe(PHOTO);
    await ReactTestRenderer.act(async () => renderer.unmount());
  });

  it('a small fix to the scanned text keeps the photo', async () => {
    vaultWith(null);
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(scanResult(SCAN, { imageUri: PHOTO }));
    const renderer = await render({ userId: 12 });

    await press(renderer, 'Chụp ảnh toa thuốc');
    await change(
      renderer,
      'Nội dung toa thuốc',
      SCAN.replace('250mg', '500mg'),
    );
    await press(renderer, 'Tách danh sách thuốc');
    expect(photoButtons(renderer)).toHaveLength(1);
    await ReactTestRenderer.act(async () => renderer.unmount());
  });

  it('pasting a different prescription drops the old photo', async () => {
    const box = vaultWith(null);
    jest
      .mocked(scanPrescriptionText)
      .mockResolvedValue(scanResult(SCAN, { imageUri: PHOTO }));
    const renderer = await render({ userId: 12 });

    await press(renderer, 'Chụp ảnh toa thuốc');
    await change(
      renderer,
      'Nội dung toa thuốc',
      '1. Cefuroxim 500mg\nNgày 2 lần, mỗi lần 1 viên, 7 ngày',
    );
    await press(renderer, 'Tách danh sách thuốc');
    expect(photoButtons(renderer)).toHaveLength(0);
    await ReactTestRenderer.act(
      () => new Promise(resolve => setTimeout(resolve, 300)),
    );
    expect(JSON.parse(box.value!).imageUri ?? null).toBeNull();
    await ReactTestRenderer.act(async () => renderer.unmount());
  });

  it('shows the photo again when a draft is restored', async () => {
    vaultWith(savedDraft({ imageUri: PHOTO }));
    const renderer = await render({ userId: 12 });

    expect(hasText(renderer, 'Đã khôi phục đơn đang nhập')).toBe(true);
    expect(photoButtons(renderer)).toHaveLength(1);
    await ReactTestRenderer.act(async () => renderer.unmount());
  });

  it('an older draft without a photo still saves', async () => {
    vaultWith(savedDraft({}));
    jest.mocked(createMedication).mockResolvedValue({} as never);
    const renderer = await render({ userId: 12 });

    expect(photoButtons(renderer)).toHaveLength(0);
    await press(renderer, SAVE(renderer));
    expect(createMedication).toHaveBeenCalledTimes(1);
    await ReactTestRenderer.act(async () => renderer.unmount());
  });

  it('cards still save when the stored photo can no longer be read', async () => {
    vaultWith(savedDraft({ imageUri: PHOTO }));
    jest.mocked(createMedication).mockResolvedValue({} as never);
    const renderer = await render({ userId: 12 });

    const thumbnail = photoButtons(renderer)[0].findByType(Image);
    await ReactTestRenderer.act(async () => {
      thumbnail.props.onError({ nativeEvent: { error: 'gone' } });
    });
    expect(photoButtons(renderer)).toHaveLength(0);
    await press(renderer, SAVE(renderer));
    expect(createMedication).toHaveBeenCalledTimes(1);
    await ReactTestRenderer.act(async () => renderer.unmount());
  });
});

it('splits different AI doses into two schedules', async () => {
  jest.mocked(parseOcrText).mockResolvedValue([
    {
      medicineName: 'Hapacol 250mg',
      dosage: 'Sáng 1 gói, tối 2 gói',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      frequencyRequiresReview: false,
      durationDays: 5,
    },
  ]);
  const renderer = await render({ aiAvailable: true });
  await openSource(renderer);
  await change(renderer, 'Nội dung toa thuốc', 'Hapacol');
  await press(renderer, 'Đồng ý cho phép AI xử lý dữ liệu y tế');
  await press(renderer, 'Phân tích toa thuốc');
  expect(nameOf(renderer, 1)).toBe('Hapacol 250mg');
  expect(nameOf(renderer, 2)).toBe('Hapacol 250mg');
  expect(hasText(renderer, 'app tách thành 2 lịch')).toBe(true);
  expect(hasText(renderer, 'Cùng hoạt chất')).toBe(false);
});
