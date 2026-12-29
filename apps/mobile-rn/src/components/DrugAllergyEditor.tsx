import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Keyboard,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  getDrugAllergies,
  updateDrugAllergies,
  type DrugAllergies,
  type DrugAllergyStatus,
} from '../api/drugAllergies';
import { ApiError } from '../api/http';
import {
  searchDrugAllergyOptions,
  type DrugAllergyOption,
} from '../screens/medicineCatalog';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

const choices: Array<[DrugAllergyStatus, string]> = [
  ['NOT_DECLARED', 'Chưa khai'],
  ['NONE', 'Không có dị ứng thuốc'],
  ['DECLARED', 'Có dị ứng thuốc'],
];

type Props = {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  readOnly: boolean;
  /**
   * What the server holds after each load or save, even once this editor is
   * gone; null when it could not be read back.
   */
  onSynced?: (value: DrugAllergies | null, profileId: number) => void;
  /** The keyboard opened over the search; scroll this field to the top. */
  onSearchCovered?: (field: React.ComponentRef<typeof View>) => void;
};

const idOf = (option: DrugAllergyOption) => `${option.kind}:${option.key}`;

const signature = ({ status, items }: DrugAllergies) =>
  [status, ...items.map(idOf).sort()].join('|');

/** Remounts per person, so one profile's draft never reaches another. */
export function DrugAllergyEditor(props: Props) {
  return (
    <EditorForProfile
      key={`${props.familyId ?? ''}:${props.profileId}`}
      {...props}
    />
  );
}

function EditorForProfile({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  readOnly,
  onSynced,
  onSearchCovered,
}: Props) {
  const mounted = useRef(true);
  const searchField = useRef<React.ComponentRef<typeof View>>(null);
  const isSearching = useRef(false);
  const [saved, setSaved] = useState<DrugAllergies | null>(null);
  const [draft, setDraft] = useState<DrugAllergies | null>(null);
  const [query, setQuery] = useState('');
  const [loadFailed, setLoadFailed] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const [message, setMessage] = useState<{ text: string; isError: boolean }>();

  const synced = useRef(onSynced);
  synced.current = onSynced;

  const load = useCallback(async () => {
    setLoadFailed(false);
    try {
      const value = await getDrugAllergies(accessToken, profileId, familyId);
      synced.current?.(value, profileId);
      if (mounted.current) {
        setSaved(value);
        setDraft(value);
      }
    } catch {
      if (mounted.current) {
        setLoadFailed(true);
      }
    }
  }, [accessToken, familyId, profileId]);

  useEffect(() => {
    mounted.current = true;
    load();
    return () => {
      mounted.current = false;
    };
  }, [load]);

  useEffect(() => {
    const subscription = Keyboard.addListener('keyboardDidShow', () => {
      if (isSearching.current && searchField.current) {
        onSearchCovered?.(searchField.current);
      }
    });
    return () => subscription.remove();
  }, [onSearchCovered]);

  function change(values: Partial<DrugAllergies>) {
    setMessage(undefined);
    setDraft(current => (current ? { ...current, ...values } : current));
  }

  async function save() {
    if (!draft) {
      return;
    }
    const wanted: DrugAllergies = {
      status: draft.status,
      items: draft.status === 'DECLARED' ? draft.items : [],
    };
    setSaving(true);
    setMessage(undefined);
    let value: DrugAllergies | null;
    let reason = '';
    try {
      value = await updateDrugAllergies(
        accessToken,
        profileId,
        {
          status: wanted.status,
          items: wanted.items.map(({ kind, key }) => ({ kind, key })),
        },
        familyId,
      );
    } catch (error) {
      reason = error instanceof ApiError ? ` ${error.message}` : '';
      // A lost response may still have been saved, so ask the server.
      value = await getDrugAllergies(accessToken, profileId, familyId).catch(
        () => null,
      );
    }
    synced.current?.(value, profileId);
    if (!mounted.current) {
      return;
    }
    setSaving(false);
    if (value) {
      setSaved(value);
    }
    if (value && signature(value) === signature(wanted)) {
      setDraft(value);
      setQuery('');
      setMessage({ text: 'Đã lưu dị ứng thuốc.', isError: false });
    } else {
      setMessage({
        text: `Chưa lưu được dị ứng thuốc.${reason}`,
        isError: true,
      });
    }
  }

  const title = (
    <Text style={[styles.title, { color: colors.text }]}>
      {`Dị ứng thuốc của ${profileName}`}
    </Text>
  );
  const hint = { color: colors.textSecondary };

  if (loadFailed) {
    return (
      <View style={styles.root}>
        {title}
        <Text style={[styles.hint, { color: colors.error }]}>
          Chưa tải được dị ứng thuốc.
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Tải lại dị ứng thuốc"
          onPress={load}
          style={[styles.chip, { borderColor: colors.outline }]}
        >
          <Text style={[styles.label, { color: colors.primary }]}>Thử lại</Text>
        </Pressable>
      </View>
    );
  }
  if (!draft || !saved) {
    return (
      <View style={styles.root}>
        {title}
        <ActivityIndicator color={colors.primary} />
      </View>
    );
  }
  if (readOnly) {
    return (
      <View style={styles.root}>
        {title}
        <Text style={[styles.hint, hint]}>
          {saved.status === 'DECLARED'
            ? saved.items.map(item => item.label).join('; ')
            : choices.find(([status]) => status === saved.status)?.[1]}
        </Text>
      </View>
    );
  }

  const isDeclared = draft.status === 'DECLARED';
  const selected = new Set(draft.items.map(idOf));
  const matches = searchDrugAllergyOptions(query);
  const options = [
    ...draft.items,
    ...matches.filter(option => !selected.has(idOf(option))),
  ];
  const isChanged =
    signature(saved) !==
    signature(isDeclared ? draft : { ...draft, items: [] });
  const canSave =
    isChanged && !isSaving && (!isDeclared || draft.items.length > 0);

  return (
    <View style={styles.root}>
      {title}
      <Text style={[styles.hint, hint]}>
        App dùng mục này để đối chiếu khi bạn quét đơn mới.
      </Text>
      <View accessibilityRole="radiogroup">
        {choices.map(([status, label]) => {
          const isSelected = draft.status === status;
          return (
            <Pressable
              key={status}
              accessibilityRole="radio"
              accessibilityLabel={label}
              accessibilityState={{ selected: isSelected, disabled: isSaving }}
              disabled={isSaving}
              onPress={() => change({ status })}
              style={styles.radioRow}
            >
              <View
                style={[
                  styles.radio,
                  {
                    borderColor: isSelected ? colors.primary : colors.textMuted,
                  },
                ]}
              >
                {isSelected ? (
                  <View
                    style={[
                      styles.radioDot,
                      { backgroundColor: colors.primary },
                    ]}
                  />
                ) : null}
              </View>
              <Text style={[styles.radioText, { color: colors.text }]}>
                {label}
              </Text>
            </Pressable>
          );
        })}
      </View>

      {isDeclared ? (
        <>
          <View ref={searchField} collapsable={false}>
            <TextInput
              accessibilityLabel="Tìm thuốc hoặc nhóm thuốc"
              autoCorrect={false}
              editable={!isSaving}
              onChangeText={setQuery}
              onFocus={() => {
                isSearching.current = true;
              }}
              onBlur={() => {
                isSearching.current = false;
              }}
              placeholder="Tìm thuốc hoặc nhóm thuốc"
              placeholderTextColor={colors.textMuted}
              style={[
                styles.input,
                {
                  backgroundColor: colors.background,
                  borderColor: colors.outline,
                  color: colors.text,
                },
              ]}
              value={query}
            />
          </View>
          <View style={styles.chips}>
            {options.map(option => {
              const isPicked = selected.has(idOf(option));
              return (
                <Pressable
                  key={idOf(option)}
                  accessibilityRole="checkbox"
                  accessibilityLabel={option.label}
                  accessibilityState={{ checked: isPicked, disabled: isSaving }}
                  disabled={isSaving}
                  onPress={() =>
                    change({
                      items: isPicked
                        ? draft.items.filter(
                            item => idOf(item) !== idOf(option),
                          )
                        : [...draft.items, option],
                    })
                  }
                  style={[
                    styles.chip,
                    {
                      backgroundColor: isPicked
                        ? colors.primarySoft
                        : colors.surface,
                      borderColor: isPicked ? colors.primary : colors.outline,
                    },
                  ]}
                >
                  {isPicked ? (
                    <Glyph name="check" color={colors.primary} size={18} />
                  ) : null}
                  <Text
                    style={[
                      styles.label,
                      { color: isPicked ? colors.primary : colors.text },
                    ]}
                  >
                    {option.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>
          <Text style={[styles.hint, hint]}>
            {`Đã chọn ${draft.items.length}. Không thấy thuốc cần tìm? Ghi vào ô dị ứng ở trên.`}
          </Text>
        </>
      ) : null}

      {message || isChanged ? (
        <Text
          accessibilityLiveRegion="polite"
          style={[
            styles.hint,
            {
              color: message
                ? message.isError
                  ? colors.error
                  : colors.success
                : colors.textSecondary,
            },
          ]}
        >
          {message?.text ?? 'Bạn chưa lưu thay đổi này.'}
        </Text>
      ) : null}
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Lưu dị ứng thuốc"
        accessibilityState={{ disabled: !canSave, busy: isSaving }}
        disabled={!canSave}
        onPress={save}
        style={[
          styles.save,
          { backgroundColor: canSave ? colors.primary : colors.surfaceLow },
        ]}
      >
        <Text
          style={[
            styles.label,
            { color: canSave ? colors.onPrimary : colors.textSecondary },
          ]}
        >
          {isSaving ? 'Đang lưu' : 'Lưu dị ứng thuốc'}
        </Text>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { gap: spacing.xs },
  title: { ...typography.section },
  hint: { ...typography.bodySmall },
  label: { ...typography.label, flexShrink: 1 },
  radioRow: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  radio: {
    width: 22,
    height: 22,
    borderRadius: radius.pill,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  radioDot: { width: 10, height: 10, borderRadius: radius.pill },
  radioText: { ...typography.body, flex: 1 },
  input: {
    ...typography.body,
    minHeight: 52,
    borderRadius: radius.sm,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
  },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: {
    minHeight: 48,
    maxWidth: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    alignSelf: 'flex-start',
    gap: spacing.xs,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  save: {
    minHeight: 52,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
});
