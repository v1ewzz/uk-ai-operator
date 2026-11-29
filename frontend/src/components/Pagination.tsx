/** Пагинация журналов: общая для «Заявок» и «Доставки». */
export default function Pagination({
  page,
  size,
  total,
  shown,
  onPage,
}: {
  page: number;
  size: number;
  total: number;
  shown: number;
  onPage: (p: number) => void;
}) {
  return (
    <div className="flex items-center justify-between text-sm text-slate-500">
      <div>{shown} из {total}</div>
      <div className="flex items-center gap-2">
        <button
          className="btn-ghost !py-1.5 !px-3"
          disabled={page === 0}
          onClick={() => onPage(page - 1)}
        >
          ←
        </button>
        <span>стр. {page + 1}</span>
        <button
          className="btn-ghost !py-1.5 !px-3"
          disabled={(page + 1) * size >= total}
          onClick={() => onPage(page + 1)}
        >
          →
        </button>
      </div>
    </div>
  );
}
