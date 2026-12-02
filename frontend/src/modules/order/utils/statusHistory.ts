import type { OrderStatus, OrderStatusHistory } from '../types';

export function latestHistoryFor(histories: OrderStatusHistory[], status: OrderStatus): OrderStatusHistory | undefined {
  const matches = histories.filter((history) => history.toStatus === status);
  if (matches.length === 0) return undefined;

  return matches.reduce((latest, entry) => {
    const timeDifference = Date.parse(entry.changedAt) - Date.parse(latest.changedAt);
    return (timeDifference > 0 || (timeDifference === 0 && entry.id > latest.id)) ? entry : latest;
  });
}
