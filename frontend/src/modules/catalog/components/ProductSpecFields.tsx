import React, { useId } from 'react';
import {
  normalizeRefreshRate,
  OS_OPTIONS,
  REFRESH_RATE_OPTIONS,
  sanitizeDecimalInput,
  SCREEN_RESOLUTION_PRESETS,
  SCREEN_SIZE_PRESETS,
  withCurrentOption,
} from '../utils/specOptions';

export type SpecFormState = {
  cpu: string;
  gpu: string;
  screenSize: string;
  screenResolution: string;
  refreshRate: string;
  battery: string;
  weight: string;
  os: string;
};

interface ProductSpecFieldsProps {
  value: SpecFormState;
  onChange: React.Dispatch<React.SetStateAction<SpecFormState>>;
}

export const SPEC_MAX_LENGTH = 255;
const SCREEN_SIZE_MAX_LENGTH = SPEC_MAX_LENGTH - ' inch'.length;
const UNIT_VALUE_MAX_LENGTH = SPEC_MAX_LENGTH - 2;

const SpecCount = ({ value, max = SPEC_MAX_LENGTH }: { value: string; max?: number }) => (
  <small className="muted" aria-hidden="true">{value.length}/{max} ký tự</small>
);

/** Bộ trường nhập thông số phần cứng: tách riêng số & đơn vị (inch / Wh / kg) và dùng enum cho Hz / Hệ điều hành. */
export const ProductSpecFields: React.FC<ProductSpecFieldsProps> = ({ value, onChange }) => {
  const baseId = useId();
  const screenSizeListId = `${baseId}-screen-sizes`;
  const resolutionListId = `${baseId}-resolutions`;

  const refreshOptions = withCurrentOption(REFRESH_RATE_OPTIONS, normalizeRefreshRate(value.refreshRate));
  const osOptions = withCurrentOption(OS_OPTIONS, value.os);

  return (
    <>
      <div className="field-row">
        <label className="field">
          <span>CPU</span>
          <input
            value={value.cpu}
            maxLength={SPEC_MAX_LENGTH}
            onChange={(e) => onChange((s) => ({ ...s, cpu: e.target.value }))}
            placeholder="VD: Intel Core Ultra 7 155H / Apple M4"
          />
          <SpecCount value={value.cpu} />
        </label>
        <label className="field">
          <span>GPU</span>
          <input
            value={value.gpu}
            maxLength={SPEC_MAX_LENGTH}
            onChange={(e) => onChange((s) => ({ ...s, gpu: e.target.value }))}
            placeholder="VD: NVIDIA GeForce RTX 4060 8GB / Intel Arc"
          />
          <SpecCount value={value.gpu} />
        </label>
      </div>

      <div className="field-row" style={{ gridTemplateColumns: '1fr 1fr 1fr' }}>
        <label className="field">
          <span>Kích thước màn hình</span>
          <div className="input-unit-wrap">
            <input
              type="text"
              inputMode="decimal"
              list={screenSizeListId}
              value={value.screenSize}
              maxLength={SCREEN_SIZE_MAX_LENGTH}
              onChange={(e) =>
                onChange((s) => ({ ...s, screenSize: sanitizeDecimalInput(e.target.value) }))
              }
              placeholder="VD: 14.2"
            />
            <span className="input-unit-tag">inch</span>
          </div>
          <SpecCount value={value.screenSize} max={SCREEN_SIZE_MAX_LENGTH} />
          <datalist id={screenSizeListId}>
            {SCREEN_SIZE_PRESETS.map((size) => (
              <option key={size} value={size} />
            ))}
          </datalist>
        </label>

        <label className="field">
          <span>Độ phân giải</span>
          <input
            type="text"
            list={resolutionListId}
            value={value.screenResolution}
            maxLength={SPEC_MAX_LENGTH}
            onChange={(e) => onChange((s) => ({ ...s, screenResolution: e.target.value }))}
            placeholder="VD: 3024 x 1964"
          />
          <SpecCount value={value.screenResolution} />
          <datalist id={resolutionListId}>
            {SCREEN_RESOLUTION_PRESETS.map((res) => (
              <option key={res} value={res} />
            ))}
          </datalist>
        </label>

        <label className="field">
          <span>Tần số quét</span>
          <select
            value={normalizeRefreshRate(value.refreshRate)}
            onChange={(e) => onChange((s) => ({ ...s, refreshRate: e.target.value }))}
          >
            <option value="">— Chọn —</option>
            {refreshOptions.map((hz) => (
              <option key={hz} value={hz}>
                {hz}
              </option>
            ))}
          </select>
        </label>
      </div>

      <div className="field-row" style={{ gridTemplateColumns: '1fr 1fr 1fr' }}>
        <label className="field">
          <span>Dung lượng pin</span>
          <div className="input-unit-wrap">
            <input
              type="text"
              inputMode="decimal"
              value={value.battery}
              maxLength={UNIT_VALUE_MAX_LENGTH}
              onChange={(e) =>
                onChange((s) => ({ ...s, battery: sanitizeDecimalInput(e.target.value) }))
              }
              placeholder="VD: 72.4"
            />
            <span className="input-unit-tag">Wh</span>
          </div>
          <SpecCount value={value.battery} max={UNIT_VALUE_MAX_LENGTH} />
        </label>

        <label className="field">
          <span>Trọng lượng</span>
          <div className="input-unit-wrap">
            <input
              type="text"
              inputMode="decimal"
              value={value.weight}
              maxLength={UNIT_VALUE_MAX_LENGTH}
              onChange={(e) =>
                onChange((s) => ({ ...s, weight: sanitizeDecimalInput(e.target.value) }))
              }
              placeholder="VD: 1.61"
            />
            <span className="input-unit-tag">kg</span>
          </div>
          <SpecCount value={value.weight} max={UNIT_VALUE_MAX_LENGTH} />
        </label>

        <label className="field">
          <span>Hệ điều hành</span>
          <select
            value={value.os}
            onChange={(e) => onChange((s) => ({ ...s, os: e.target.value }))}
          >
            <option value="">— Chọn —</option>
            {osOptions.map((osName) => (
              <option key={osName} value={osName}>
                {osName}
              </option>
            ))}
          </select>
        </label>
      </div>
    </>
  );
};
