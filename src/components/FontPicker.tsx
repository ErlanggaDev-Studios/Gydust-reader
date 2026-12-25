import { FONT_PACKS, READER_FONTS, fontByKey, fontStack } from '../fonts';

export default function FontPicker(props: {
  value: string;
  onChange: (key: string) => void;
  compact?: boolean;
}) {
  const { value, onChange, compact } = props;
  return (
    <div className={compact ? 'font-picker font-picker--compact' : 'font-picker'}>
      {FONT_PACKS.map((pack) => {
        const fonts = READER_FONTS.filter((font) => font.pack === pack.key);
        if (!fonts.length) return null;
        return (
          <div className="font-pack" key={pack.key}>
            <span className="font-pack-label">{pack.label}</span>
            <div className="font-grid" role="group" aria-label={`Huruf ${pack.label}`}>
              {fonts.map((font) => {
                const selected = font.key === fontByKey(value).key;
                return (
                  <button
                    key={font.key}
                    type="button"
                    className={`font-choice${selected ? ' font-choice--selected' : ''}`}
                    onClick={() => onChange(font.key)}
                    aria-pressed={selected}
                    style={{ fontFamily: fontStack(font.key) }}
                  >
                    {font.label}
                  </button>
                );
              })}
            </div>
          </div>
        );
      })}
    </div>
  );
}
