/** Trích xuất chữ số nguyên dương từ chuỗi tiền tệ có dấu chấm (VD: "45.000.000" -> 45000000). */
export const parseMoneyDigits = (value: string): number => {
  const digits = value.replace(/\D/g, '');
  if (!digits) return 0;
  return Number(digits) || 0;
};

/** Định dạng chuỗi/số thành dạng có dấu chấm phân tách hàng nghìn (VD: 45000000 -> "45.000.000"). */
export const formatMoneyDots = (value: string | number | null | undefined): string => {
  if (value == null || value === '') return '';
  const digits =
    typeof value === 'number'
      ? value > 0
        ? String(Math.round(value))
        : ''
      : String(value)
          .replace(/\D/g, '')
          .replace(/^0+(?=\d)/, '');

  if (!digits || digits === '0') return '';
  return digits.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
};
