import {
  ArrowClockwiseIcon,
  ArrowCounterClockwiseIcon,
  ArrowsInIcon,
  CaretDownIcon,
  DotsThreeIcon,
  FilmStripIcon,
  ImageIcon,
  LockSimpleIcon,
  PaintBrushIcon,
  TrashIcon,
  XIcon,
} from "@phosphor-icons/react"
import type { TFunction } from "i18next"
import { useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { toast } from "sonner"
import { ConfirmSheet, DestructiveButton, Group, GroupedPage, Intro, ListRow, Sheet, SheetActions, SwitchRow } from "@/components/grouped"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { Checkbox } from "@/components/ui/checkbox"
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@/components/ui/empty"
import { Spinner } from "@/components/ui/spinner"
import { listTrash, refreshCompress, type TrashEntry, trashSaves, useCompress } from "@/lib/compress"
import { formatBytes, formatDateTime, formatDuration, formatNumber } from "@/lib/format"
import { refreshLibrary } from "@/lib/store"
import {
  type ActionAnswer,
  coalesced,
  deleteUnits,
  emptyFigures,
  emptyTrash,
  groupTrash,
  restoreUnits,
  TRASH_GROUPS,
  type TrashGroup,
  type TrashGroupKind,
  type UnitRef,
  unitsOf,
} from "@/lib/trash"
import { cn } from "@/lib/utils"

type Pending = { kind: "delete" | "empty"; units: UnitRef[]; count: number; size: number } | null

const refKey = (u: UnitRef) => `${u.itemId}|${u.key}`

/**
 * The trash (ADR 0023, Amendment (0.14.0)): every trashed shot by day, then by place (a NAS folder's directory, or a
 * phone's backup in the server trash), with counts and sizes. Restore puts a shot back exactly where it was (refused,
 * with the file in the way named, when another file took its place); Delete permanently and Empty trash ask first and
 * say how much they free. NAS shots are the .hoard-trash files Hoard lists too; originals of compressed videos are
 * restored and emptied through compression's own journals; an entry a compression holds is never touched.
 */
export function TrashPage() {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const { info } = useCompress()
  const [list, setList] = useState<TrashEntry[] | null>(null)
  const [failed, setFailed] = useState(false)
  const [open, setOpen] = useState<ReadonlySet<string>>(new Set())
  const [chosen, setChosen] = useState<ReadonlySet<string>>(new Set())
  const [pending, setPending] = useState<Pending>(null)
  const [busy, setBusy] = useState(false)
  const [menu, setMenu] = useState<TrashGroup | null>(null)

  // Loaded on open, after this page's own actions and on Refresh only, one load at a time (0.15.0: no polling; the
  // whole trash, page after page, used to be fetched on every compression poll and on a timer).
  const load = useMemo(
    () =>
      coalesced(
        listTrash,
        (l) => {
          setList(l)
          setFailed(false)
        },
        () => setFailed(true)
      ),
    []
  )
  useEffect(() => load(), [load])

  const groups = useMemo(() => groupTrash(list ?? []), [list])
  const days = useMemo(() => {
    const out: { day: string; groups: TrashGroup[]; shots: number; size: number }[] = []
    for (const g of groups) {
      let d = out[out.length - 1]
      if (!d || d.day !== g.day) out.push((d = { day: g.day, groups: [], shots: 0, size: 0 }))
      d.groups.push(g)
      d.shots += g.shots.length
      d.size += g.size
    }
    return out
  }, [groups])
  const figures = useMemo(() => emptyFigures(list ?? []), [list])
  // The selection: units still in the trash.
  const selected = useMemo(() => {
    const present = new Map<string, { ref: UnitRef; size: number }>()
    for (const e of list ?? []) for (const u of unitsOf(e)) if (!u.held) present.set(`${e.id}|${u.key}`, { ref: { itemId: e.id, key: u.key }, size: u.size })
    return [...chosen].flatMap((k) => (present.has(k) ? [present.get(k)!] : []))
  }, [chosen, list])

  const report = (ans: ActionAnswer, kind: "restore" | "delete") => {
    const refused = Object.entries(ans.refused)
    if (ans.done.length) {
      toast.success(kind === "restore" ? t("trash.restored", { count: ans.done.length }) : t("trash.deleted", { count: ans.done.length, size: formatBytes(ans.size, lang) }))
    }
    if (refused.length) {
      const [k, why] = refused[0]
      const name = ans.names?.[k]
      toast.error(
        name
          ? t("trash.refusedTaken", { count: refused.length, name })
          : t("trash.refused", { count: refused.length, reason: t(`trash.reason.${why}`, { defaultValue: t(`compress.unavailable.${why}`, { defaultValue: why }) }) })
      )
    }
    if (ans.keptBy?.length) toast.message(t("trash.keptBy", { by: ans.keptBy.map((b) => t(`trash.kept.${b}`, { defaultValue: b })).join(", ") }))
    setChosen(new Set())
    void refreshCompress()
    void refreshLibrary()
    load()
  }

  const restore = async (units: UnitRef[]) => {
    if (!units.length) return
    setBusy(true)
    try {
      report(await restoreUnits(units), "restore")
    } catch {
      toast.error(t("trash.actionFailed"))
    } finally {
      setBusy(false)
    }
  }

  const toggle = (keys: string[], on: boolean) =>
    setChosen((prev) => {
      const next = new Set(prev)
      for (const k of keys) {
        if (on) next.add(k)
        else next.delete(k)
      }
      return next
    })

  if (!list) {
    return (
      <div className="grid flex-1 place-items-center" role="status">
        {failed ? <p className="text-muted-foreground">{t("trash.loadFailed")}</p> : <Spinner className="size-6 text-muted-foreground" />}
      </div>
    )
  }
  if (list.length === 0) {
    return (
      <Empty className="flex-1">
        <EmptyHeader>
          <EmptyMedia variant="icon">
            <TrashIcon />
          </EmptyMedia>
          <EmptyTitle>{t("trash.emptyTitle")}</EmptyTitle>
          <EmptyDescription>{t("trash.emptyHint")}</EmptyDescription>
        </EmptyHeader>
        <EmptyContent>
          <Button variant="outline" onClick={load} data-testid="trash-refresh">
            <ArrowClockwiseIcon data-icon="inline-start" />
            {t("trash.refresh")}
          </Button>
        </EmptyContent>
      </Empty>
    )
  }
  const selSize = selected.reduce((s, x) => s + x.size, 0)
  const trashDays = info?.trashDays ?? 30

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      {selected.length > 0 ? (
        <div className="mx-3 mt-2 flex flex-wrap items-center gap-2 rounded-xl border bg-card px-3 py-2 md:mx-4" role="toolbar" aria-label={t("select.toolbar")} data-testid="trash-toolbar">
          <Button variant="ghost" size="icon" onClick={() => setChosen(new Set())} aria-label={t("select.clear")}>
            <XIcon />
          </Button>
          <span className="mr-2 text-[0.9375rem] font-medium tabular-nums" role="status">
            {t("select.count", { count: selected.length, formatted: formatNumber(selected.length, lang) })}
            <span className="ml-2 text-sm font-normal text-muted-foreground">{formatBytes(selSize, lang)}</span>
          </span>
          <Button variant="outline" disabled={busy} onClick={() => void restore(selected.map((x) => x.ref))} data-testid="trash-restore-selection">
            <ArrowCounterClockwiseIcon data-icon="inline-start" />
            {t("trash.restore")}
          </Button>
          <Button
            variant="outline"
            className="text-destructive"
            disabled={busy}
            onClick={() => setPending({ kind: "delete", units: selected.map((x) => x.ref), count: selected.length, size: selSize })}
            data-testid="trash-delete-selection"
          >
            <TrashIcon data-icon="inline-start" />
            {t("trash.deletePermanently")}
          </Button>
        </div>
      ) : null}
      <GroupedPage testId="trash">
        <h1 className="mx-0.5 mb-1 text-lg font-semibold">{t("trash.title")}</h1>
        <Intro>{t("trash.intro")}</Intro>

        <Group footnote={t("trash.autoEmptyNote", { count: trashDays })}>
          <ListRow
            title={t("trash.total")}
            value={<span data-testid="trash-totals">{t("trash.totals", { count: figures.count, formatted: formatNumber(figures.count, lang), size: formatBytes(figures.size, lang) })}</span>}
          />
          <ListRow icon={ArrowClockwiseIcon} tone="brand" title={t("trash.refresh")} subtitle={t("trash.refreshHint")} disabled={busy} onClick={load} testId="trash-refresh" />
        </Group>

        {days.map((d) => (
          <Group
            key={d.day}
            title={formatDay(d.day, lang)}
            footnote={t("trash.groupCount", { count: d.shots, formatted: formatNumber(d.shots, lang), size: formatBytes(d.size, lang) })}
            testId="trash-day"
            data-day={d.day}
          >
            {d.groups.map((g) => (
              <GroupRow
                key={g.key}
                group={g}
                open={open.has(g.key)}
                onToggle={() => setOpen((prev) => toggleSet(prev, g.key))}
                chosen={chosen}
                onChoose={toggle}
                onMenu={() => setMenu(g)}
              />
            ))}
          </Group>
        ))}

        {figures.count > 0 && (
          <Group title={t("trash.emptyGroup")} footnote={t("trash.emptyGroupHint")}>
            <ListRow icon={TrashIcon} tone="danger" title={t("trash.empty")} disabled={busy} onClick={() => setPending({ kind: "empty", units: [], ...figures })} testId="trash-empty" />
          </Group>
        )}
      </GroupedPage>

      <GroupSheet
        group={menu}
        busy={busy}
        onClose={() => setMenu(null)}
        onRestore={(g) => {
          setMenu(null)
          void restore(g.units)
        }}
        onDelete={(g) => {
          setMenu(null)
          setPending({ kind: "delete", units: g.units, count: g.shots.length - g.held, size: groupFreeable(g) })
        }}
      />

      <ConfirmSheet
        open={pending?.kind === "delete"}
        title={t("trash.deleteTitle", { count: pending?.count ?? 0 })}
        body={t("trash.deleteBody", { count: pending?.count ?? 0, size: formatBytes(pending?.size ?? 0, lang) })}
        action={t("trash.deletePermanently")}
        onClose={() => setPending(null)}
        onConfirm={async () => {
          if (!pending) return
          setBusy(true)
          try {
            report(await deleteUnits(pending.units), "delete")
          } catch {
            toast.error(t("trash.actionFailed"))
          } finally {
            setBusy(false)
          }
        }}
      />
      <EmptyDialog
        open={pending?.kind === "empty"}
        entries={list}
        onClose={() => setPending(null)}
        onEmpty={async (groups) => {
          const f = emptyFigures(list, groups)
          setBusy(true)
          try {
            const ans = await emptyTrash(f.count, f.size, groups)
            if ("done" in ans) report(ans, "delete")
            else {
              toast.message(t("trash.changed"))
              load()
            }
          } catch {
            toast.error(t("trash.actionFailed"))
          } finally {
            setBusy(false)
          }
        }}
      />
    </div>
  )
}

const toggleSet = (s: ReadonlySet<string>, k: string) => {
  const next = new Set(s)
  if (next.has(k)) next.delete(k)
  else next.add(k)
  return next
}

const groupFreeable = (g: TrashGroup) =>
  g.shots.reduce((s, e) => s + unitsOf(e).filter((u) => !u.held && g.units.some((r) => r.itemId === e.id && r.key === u.key)).reduce((a, u) => a + u.size, 0), 0)

/** "Wednesday, 26 November 2026" from "2026-11-26" (a calendar date: no time zone shift). */
function formatDay(day: string, lang: string): string {
  const [y, m, d] = day.split("-").map(Number)
  if (!y || !m || !d) return day
  return new Intl.DateTimeFormat(lang, { weekday: "long", day: "numeric", month: "long", year: "numeric", timeZone: "UTC" }).format(new Date(Date.UTC(y, m - 1, d)))
}

function placeOf(g: TrashGroup, t: TFunction) {
  return g.source === "server" ? t("trash.serverPlace", { device: g.device || t("compress.backup.phone") }) : g.folderName || t("trash.nasFolder")
}

/** A place of a day: select all of it, open its shots under it, its ⋯ sheet (Restore, Delete permanently). */
function GroupRow({
  group: g,
  open,
  onToggle,
  chosen,
  onChoose,
  onMenu,
}: {
  group: TrashGroup
  open: boolean
  onToggle: () => void
  chosen: ReadonlySet<string>
  onChoose: (keys: string[], on: boolean) => void
  onMenu: () => void
}) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const keys = g.units.map(refKey)
  const all = keys.length > 0 && keys.every((k) => chosen.has(k))
  const some = keys.some((k) => chosen.has(k))
  const place = placeOf(g, t)
  return (
    <div data-testid="trash-group" data-source={g.source} data-icon-row="">
      <div className="flex min-h-12 items-center gap-3 pr-1.5 pl-[15px]">
        <span className="grid size-5 shrink-0 place-items-center">
          {keys.length > 0 && (
            <Checkbox checked={all ? true : some ? "indeterminate" : false} onCheckedChange={(v) => onChoose(keys, v === true)} aria-label={t("trash.selectGroup", { place })} />
          )}
        </span>
        <button
          type="button"
          className="flex min-w-0 flex-1 items-center gap-3 self-stretch py-2 text-left outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          onClick={onToggle}
          aria-expanded={open}
          data-testid="trash-group-toggle"
        >
          <span className="flex min-w-0 flex-1 flex-col">
            <span className="truncate text-[0.9375rem]">
              <span className="font-medium">{place}</span>
              {g.dir && <span className="font-mono text-[0.8125rem] text-muted-foreground"> / {g.dir}</span>}
            </span>
            <span className="text-[0.8125rem] text-muted-foreground tabular-nums" data-testid="trash-group-count">
              {t("trash.groupCount", { count: g.shots.length, formatted: formatNumber(g.shots.length, lang), size: formatBytes(g.size, lang) })}
              {g.held > 0 && ` · ${t("trash.heldCount", { count: g.held })}`}
            </span>
          </span>
          <CaretDownIcon className={cn("size-4 shrink-0 text-muted-foreground transition-transform", !open && "-rotate-90")} aria-hidden />
        </button>
        {g.units.length > 0 && (
          <Button variant="ghost" size="icon" onClick={onMenu} aria-label={t("trash.groupMenu", { place })} data-testid="trash-group-menu">
            <DotsThreeIcon weight="bold" />
          </Button>
        )}
      </div>
      {open && (
        <div className="border-t bg-muted/30 [&>*+*]:border-t">
          {g.shots.map((e) => (
            <EntryRow key={e.id} entry={e} group={g} chosen={chosen} onChoose={onChoose} />
          ))}
        </div>
      )}
    </div>
  )
}

/** A place's actions: Restore, then Delete permanently alone in the last group. */
function GroupSheet({
  group: g,
  busy,
  onClose,
  onRestore,
  onDelete,
}: {
  group: TrashGroup | null
  busy: boolean
  onClose: () => void
  onRestore: (g: TrashGroup) => void
  onDelete: (g: TrashGroup) => void
}) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  return (
    <Sheet
      open={!!g}
      onClose={onClose}
      title={g ? placeOf(g, t) + (g.dir ? ` / ${g.dir}` : "") : ""}
      subtitle={g ? t("trash.groupCount", { count: g.shots.length, formatted: formatNumber(g.shots.length, lang), size: formatBytes(g.size, lang) }) : null}
      testId="trash-group-sheet"
    >
      {g && (
        <>
          <Group>
            <ListRow icon={ArrowCounterClockwiseIcon} title={t("trash.restore")} subtitle={t("trash.restoreHint")} disabled={busy} onClick={() => onRestore(g)} testId="trash-group-restore" />
          </Group>
          <Group title={t("trash.deleteGroup")} footnote={t("trash.deleteGroupHint")}>
            <ListRow icon={TrashIcon} tone="danger" title={t("trash.deletePermanently")} disabled={busy} onClick={() => onDelete(g)} testId="trash-group-delete" />
          </Group>
        </>
      )}
    </Sheet>
  )
}

function EntryRow({ entry: e, group: g, chosen, onChoose }: { entry: TrashEntry; group: TrashGroup; chosen: ReadonlySet<string>; onChoose: (keys: string[], on: boolean) => void }) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const unit = unitsOf(e).find((u) => g.units.some((r) => r.itemId === e.id && r.key === u.key)) ?? unitsOf(e).find((u) => u.held)
  const key = unit ? `${e.id}|${unit.key}` : ""
  const held = !!unit?.held
  const Icon = e.kind === "video" ? FilmStripIcon : ImageIcon
  return (
    <div className="flex gap-3 py-2.5 pr-[15px] pl-[47px]" data-testid="trash-entry" data-name={e.name}>
      {held ? (
        <LockSimpleIcon className="mt-0.5 size-4 shrink-0 text-warning" aria-label={t("compress.trash.held")} />
      ) : (
        <Checkbox checked={chosen.has(key)} onCheckedChange={(v) => onChoose([key], v === true)} aria-label={e.name} className="mt-0.5" />
      )}
      <Icon className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
      <div className="flex min-w-0 flex-1 flex-col gap-0.5">
        <div className="flex flex-wrap items-center gap-2">
          <span className="truncate text-[0.9375rem] font-medium">{e.name}</span>
          {e.compressedTo && (
            <Badge variant="secondary">
              <ArrowsInIcon />
              {t("compress.badge.original")}
            </Badge>
          )}
          {e.edits && (
            <Badge variant="secondary" data-testid="trash-edits">
              <PaintBrushIcon />
              {t("trash.edited")}
            </Badge>
          )}
          {e.durationMs ? <span className="text-sm text-muted-foreground tabular-nums">{formatDuration(e.durationMs)}</span> : null}
          <span className="text-sm text-muted-foreground tabular-nums">{formatBytes(unit?.size ?? e.size, lang)}</span>
        </div>
        {held && <p className="text-sm text-muted-foreground" data-testid="trash-held">{t("compress.trash.held")}</p>}
        {e.compression && !held && (
          <p className="text-sm text-muted-foreground" data-testid="trash-label">
            {e.compression.role === "output" ? t("compress.trash.labelOutput") : t("compress.trash.label")}
            {" · "}
            {t("compress.trash.saves", { size: formatBytes(trashSaves(e), lang) })}
          </p>
        )}
        {unit?.purgeAfter && !held ? (
          <p className="text-sm text-muted-foreground">{t("trash.until", { date: formatDateTime(unit.purgeAfter, lang) })}</p>
        ) : null}
      </div>
    </div>
  )
}

/**
 * Empty trash, group by group (review of #84): what the web gallery moved, what Hoard trashed on your devices (before
 * 0.14.0 too), and the originals of compressed videos, each with its count and size and a checkbox (all on); only the
 * checked groups are emptied.
 */
function EmptyDialog({ open, entries, onClose, onEmpty }: { open: boolean; entries: TrashEntry[]; onClose: () => void; onEmpty: (g: TrashGroupKind[]) => Promise<void> }) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const [off, setOff] = useState<ReadonlySet<TrashGroupKind>>(new Set())
  const [busy, setBusy] = useState(false)
  const groups = TRASH_GROUPS.map((g) => ({ g, ...emptyFigures(entries, [g]) })).filter((x) => x.count > 0)
  const chosen = groups.filter((x) => !off.has(x.g)).map((x) => x.g)
  const total = emptyFigures(entries, chosen)
  return (
    <Sheet open={open} onClose={onClose} title={t("trash.emptyTitleConfirm")} subtitle={t("trash.emptyChoose")} testId="empty-dialog">
      <Group
        title={t("trash.emptyWhat")}
        footnote={
          <span className="text-[0.9375rem] text-foreground" data-testid="empty-total">
            {total.count > 0
              ? t("trash.emptyBody", { count: total.count, formatted: formatNumber(total.count, lang), size: formatBytes(total.size, lang) })
              : t("trash.emptyNone")}
          </span>
        }
      >
        {groups.map(({ g, count, size }) => (
          <div key={g} data-testid="empty-group" data-group={g}>
            <SwitchRow
              title={t(`trash.group.${g}`)}
              subtitle={`${t("trash.groupCount", { count, formatted: formatNumber(count, lang), size: formatBytes(size, lang) })} · ${t(`trash.groupHint.${g}`)}`}
              checked={!off.has(g)}
              onChange={(on) =>
                setOff((prev) => {
                  const n = new Set(prev)
                  if (on) n.delete(g)
                  else n.add(g)
                  return n
                })
              }
            />
          </div>
        ))}
      </Group>
      <SheetActions>
        <Button variant="outline" onClick={onClose}>
          {t("common.cancel")}
        </Button>
        <DestructiveButton
          disabled={total.count === 0}
          busy={busy}
          data-testid="empty-action"
          onClick={async () => {
            setBusy(true)
            try {
              await onEmpty(chosen)
            } finally {
              setBusy(false)
              onClose()
            }
          }}
        >
          {t("trash.empty")}
        </DestructiveButton>
      </SheetActions>
    </Sheet>
  )
}
