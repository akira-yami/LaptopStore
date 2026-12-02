import { apiErrorMessage } from '@/components/ui';
import { useEffect, useState } from 'react';
import { AdminCatalogPage } from '../types';

export const ADMIN_CATALOG_PAGE_SIZE = 20;

export function useAdminCatalogPage<T>(
    fetchPage: (page: number, size: number, signal: AbortSignal) => Promise<AdminCatalogPage<T>>,
    errorMessage: string,
) {
    const [page, setPage] = useState(1);
    const [data, setData] = useState<AdminCatalogPage<T>>();
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [version, setVersion] = useState(0);

    useEffect(() => {
        const controller = new AbortController();
        setLoading(true);
        setError(null);
        void fetchPage(page - 1, ADMIN_CATALOG_PAGE_SIZE, controller.signal)
            .then((result) => {
                if (controller.signal.aborted) return;
                const lastPage = Math.max(1, result.totalPages);
                if (page > lastPage) {
                    setPage(lastPage);
                    return;
                }
                setData(result);
                setLoading(false);
            })
            .catch((err) => {
                if (controller.signal.aborted) return;
                setError(apiErrorMessage(err, errorMessage));
                setLoading(false);
            });
        return () => controller.abort();
    }, [page, version, fetchPage, errorMessage]);

    return {
        page, setPage, loading, error,
        rows: data?.content ?? [],
        total: data?.totalElements ?? 0,
        reload: () => setVersion((current) => current + 1),
    };
}
