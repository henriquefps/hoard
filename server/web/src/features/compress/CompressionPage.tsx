import {
  ArrowCounterClockwiseIcon,
  ArrowsInIcon,
  DeviceMobileIcon,
  DownloadSimpleIcon,
  FileTextIcon,
  HourglassIcon,
  PauseIcon,
  PlayIcon,
  TrashIcon,
  XIcon,
} from "@phosphor-icons/react"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { toast } from "sonner"
import { Block, ConfirmSheet, Group, GroupedPage, Intro, ListRow, Sheet, SwitchRow } from "@/components/grouped"
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@/components/ui/empty"
import { Spinner } from "@/components/ui/spinner"
import {
  type BatchAnswer,
  cancelJob,
  type CItem,
  type CompressInfo,
  defaultProfile,
  type Estimate,
  estimateTotals,
  failKey,
  IN_TRASH_STATES,
  type Job,
  jobFraction,
  jobTotals,
  listItems,
  listJobs,
  logUrl,
  metaUrl,
  type Part,
  patchJob,
  purgeItems,
  refreshCompress,
  restoreItems,
  skipKey,
  skipList,
  splitJobs,
  type Target,
  targetGate,
  unavailableKey,
  useCompress,
} from "@/lib/compress"
import { formatBytes, formatDateTime, formatNumber } from "@/lib/format"
import { navigate } from "@/lib/router"
import { useLibraryState } from "@/lib/store"
import { formatEta, isPhoneJob, percent, selectionLabel } from "./format"
import { CompressDialog, type CompressRequest } from "./CompressDialog"
import { Progress, SpaceNote } from "./parts"

const TARGETS: Target[] = ["nas", "backup", "phone"]

/**
 * The Compression view (ADR 0025 "Web gallery"), a grouped page: the server's state, totals (saved = emptied originals,
 * what is in the trash), the whole library's estimate, jobs in progress, the folders compressed automatically (their
 * switch), and the history. A job opens its sheet (progress, Pause/Resume, its items, Cancel last); an item opens its
 * own (state with reason, sizes, q, VMAF, timings, the log, the metadata download, Restore, Empty now last). Phone jobs
 * are read-only (the phone does their replace).
 */
export function CompressionPage() {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const { info, roots, tick, loaded } = useCompress()
  const { library } = useLibraryState()
  const [jobs, setJobs] = useState<Job[] | null>(null)
  const [failed, setFailed] = useState(false)
  const [openJob, setOpenJob] = useState<string | null>(null)

  useEffect(() => {
    if (!info) return
    let stop = false
    listJobs()
      .then((j) => {
        if (stop) return
        setJobs(j)
        setFailed(false)
      })
      .catch(() => !stop && setFailed(true))
    return () => {
      stop = true
    }
  }, [info, tick])

  const split = useMemo(() => splitJobs(jobs ?? []), [jobs])
  const totals = useMemo(() => jobTotals(jobs ?? []), [jobs])
  const label = (j: Job) => j.name || selectionLabel(j.select, library.folders, roots, t)
  const shown = jobs?.find((j) => j.id === openJob) ?? null

  if (!loaded) {
    return (
      <div className="grid flex-1 place-items-center" role="status">
        <Spinner className="size-6 text-muted-foreground" />
      </div>
    )
  }
  if (!info) {
    return (
      <Empty className="flex-1">
        <EmptyHeader>
          <EmptyMedia variant="icon">
            <ArrowsInIcon />
          </EmptyMedia>
          <EmptyTitle>{t("compress.title")}</EmptyTitle>
          <EmptyDescription>{t("compress.unavailable.no_gpu")}</EmptyDescription>
        </EmptyHeader>
      </Empty>
    )
  }

  const blocked = TARGETS.filter((tg) => tg !== "phone").flatMap((tg) => {
    const g = targetGate(info, tg)
    return g.ok ? [] : [{ tg, reason: g.reason }]
  })

  return (
    <GroupedPage testId="compression">
      <h1 className="mx-0.5 mb-1 text-lg font-semibold">{t("compress.title")}</h1>
      <Intro>{t("compress.page.intro")}</Intro>

      <Group title={t("compress.page.server")} footnote={t("compress.page.av1Hint")}>
        <ListRow
          title={t("compress.page.gpu")}
          value={info.gpu}
          subtitle={info.gpu ? undefined : t(unavailableKey(info.reason))}
          testId="compress-gpu"
        />
        <ListRow title={t("compress.page.av1")} value={info.offerAv1 ? t("compress.page.offered") : t("compress.page.notOffered")} />
        {blocked.map(({ tg, reason }) => (
          <ListRow key={tg} title={t(`compress.targetName.${tg}`)} subtitle={t(unavailableKey(reason))} value={t("compress.page.off")} />
        ))}
        {(info.attention?.stalled ?? 0) > 0 && (
          <ListRow title={t("compress.status.stalled", { count: info.attention?.stalled ?? 0 })} titleClassName="whitespace-normal text-warning" testId="compress-stalled" />
        )}
      </Group>

      <Group title={t("compress.page.totals")} footnote={t("compress.trash.autoEmpty", { count: info.trashDays ?? 30 })} testId="compress-totals">
        <ListRow title={t("compress.history.saved")} value={formatBytes(totals.saved, lang)} />
        <ListRow title={t("compress.history.inTrash")} value={formatBytes(totals.inTrash, lang)} />
        <ListRow title={t("compress.history.compressed")} value={formatNumber(totals.replaced, lang)} />
      </Group>

      {targetGate(info, "nas").ok && Object.keys(library.folders).length > 0 && <LibraryEstimate info={info} folders={library.folders} />}

      {!jobs ? (
        <div className="grid place-items-center py-10" role="status">
          {failed ? <p className="text-muted-foreground">{t("compress.loadFailed")}</p> : <Spinner className="size-6 text-muted-foreground" />}
        </div>
      ) : (
        <>
          <Group title={t("compress.jobs.title")} testId="compress-running">
            {split.running.length === 0 ? (
              <ListRow title={t("compress.jobs.none")} titleClassName="text-muted-foreground" />
            ) : (
              split.running.map((j) => <JobRow key={j.id} job={j} label={label(j)} onOpen={() => setOpenJob(j.id)} />)
            )}
          </Group>

          <Group title={t("compress.auto.list")} footnote={split.auto.length > 0 ? t("compress.auto.listHint") : undefined} testId="compress-auto">
            {split.auto.length === 0 ? (
              <ListRow title={t("compress.auto.none")} titleClassName="text-muted-foreground" />
            ) : (
              split.auto.map((j) =>
                isPhoneJob(j) ? (
                  <ListRow key={j.id} title={label(j)} subtitle={t(`compress.targetName.${j.target}`)} value={t("compress.jobs.readOnly")} />
                ) : (
                  <SwitchRow
                    key={j.id}
                    title={label(j)}
                    subtitle={t(`compress.targetName.${j.target}`)}
                    checked
                    testId="auto-off"
                    onChange={async () => {
                      try {
                        await patchJob(j.id, { auto: false })
                        toast.success(t("compress.auto.off"))
                        void refreshCompress()
                      } catch {
                        toast.error(t("compress.actionFailed"))
                      }
                    }}
                  />
                )
              )
            )}
          </Group>

          <Group title={t("compress.history.title")} testId="compress-history">
            {split.history.length === 0 ? (
              <ListRow title={t("compress.history.none")} titleClassName="text-muted-foreground" />
            ) : (
              split.history.map((j) => <JobRow key={j.id} job={j} label={label(j)} onOpen={() => setOpenJob(j.id)} />)
            )}
          </Group>
        </>
      )}

      <JobSheet job={shown} label={shown ? label(shown) : ""} onClose={() => setOpenJob(null)} />
    </GroupedPage>
  )
}

const profileKey = (p: string) => (p === "hevc-cq30" ? "smaller" : p.startsWith("av1") ? "av1" : "same")

/** The line under a job's name: target, profile, automatic, and when. */
function useJobLine(job: Job) {
  const { t, i18n } = useTranslation()
  return [
    t(`compress.targetName.${job.target}`),
    t(`compress.profile.${profileKey(job.profile)}`),
    job.auto ? t("compress.auto.badge") : null,
    isPhoneJob(job) ? t("compress.jobs.readOnly") : null,
    formatDateTime(job.createdAt, i18n.language),
  ]
    .filter(Boolean)
    .join(" · ")
}

/** What a job skipped and what failed, by reason. */
function useJobReasons(job: Job) {
  const { t } = useTranslation()
  const skipped = Object.entries(job.skipped).filter(([, n]) => n > 0)
  const failed = Object.entries(job.failed).filter(([, n]) => n > 0)
  return [
    ...skipped.map(([r, n]) => t("compress.estimate.skipped", { count: n, reason: t(skipKey(r), { count: n }) })),
    ...failed.map(([r, n]) => t("compress.history.failed", { count: n, reason: t(failKey(r)) })),
  ].join(" · ")
}

/** How far a running job is, or how a finished one ended. */
function useJobState(job: Job) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  if (job.state === "active" || job.state === "paused") {
    return [
      t("compress.jobs.progress", { done: job.progress.done, total: job.progress.done + job.progress.toDo }),
      job.progress.current?.percent !== undefined ? t("compress.jobs.current", { percent: job.progress.current.percent }) : null,
      job.progress.toDo > 0 ? t("compress.jobs.eta", { time: formatEta(job.progress.etaMs, t) }) : null,
      job.paused ? t("compress.jobs.paused") : null,
    ]
      .filter(Boolean)
      .join(" · ")
  }
  return [
    t(`compress.jobs.state.${job.state}`),
    job.finishedAt ? formatDateTime(job.finishedAt, lang) : null,
    t("compress.history.savedValue", { size: formatBytes(job.bytes.saved, lang) }),
    job.bytes.inTrash > 0 ? t("compress.history.inTrashValue", { size: formatBytes(job.bytes.inTrash, lang) }) : null,
  ]
    .filter(Boolean)
    .join(" · ")
}

/** A job: its name, its state, what it skipped; opens its sheet. */
function JobRow({ job, label, onOpen }: { job: Job; label: string; onOpen: () => void }) {
  const { t } = useTranslation()
  const state = useJobState(job)
  const reasons = useJobReasons(job)
  const running = job.state === "active" || job.state === "paused"
  return (
    <div data-testid="job" data-job={job.id} data-icon-row="">
      <ListRow
        icon={isPhoneJob(job) ? DeviceMobileIcon : ArrowsInIcon}
        title={label}
        subtitle={[state, reasons].filter(Boolean).join(" · ")}
        mark="chevron"
        onClick={onOpen}
        testId="job-open"
      >
        {running && <Progress value={jobFraction(job)} className="mt-1.5" label={t("compress.jobs.progressLabel", { name: label })} />}
      </ListRow>
    </div>
  )
}

/** A job's sheet: its progress, Pause/Resume, its items (each opens its own sheet), Cancel alone at the end. */
function JobSheet({ job, label, onClose }: { job: Job | null; label: string; onClose: () => void }) {
  return (
    <Sheet open={!!job} onClose={onClose} title={label} subtitle={job ? <JobLine job={job} /> : null} testId="job-sheet" size="lg">
      {job && <JobBody job={job} label={label} />}
    </Sheet>
  )
}

function JobLine({ job }: { job: Job }) {
  return <>{useJobLine(job)}</>
}

function JobBody({ job, label }: { job: Job; label: string }) {
  const { t } = useTranslation()
  const { tick } = useCompress()
  const state = useJobState(job)
  const reasons = useJobReasons(job)
  const [items, setItems] = useState<CItem[] | null>(null)
  const [item, setItem] = useState<string | null>(null)
  const [confirm, setConfirm] = useState(false)
  const running = job.state === "active" || job.state === "paused"
  const readOnly = isPhoneJob(job)

  const load = useCallback(() => {
    listItems({ jobId: job.id })
      .then(setItems)
      .catch(() => setItems([]))
  }, [job.id])
  useEffect(load, [load, tick])

  const pause = async () => {
    try {
      await patchJob(job.id, { paused: !job.paused })
      void refreshCompress()
    } catch {
      toast.error(t("compress.actionFailed"))
    }
  }

  return (
    <>
      <Group title={t("compress.job.state")} footnote={reasons || undefined}>
        <ListRow title={state} titleClassName="whitespace-normal">
          {running && <Progress value={jobFraction(job)} className="mt-1.5" label={t("compress.jobs.progressLabel", { name: label })} />}
        </ListRow>
      </Group>

      {running && !readOnly && (
        <Group>
          <ListRow
            icon={job.paused ? PlayIcon : PauseIcon}
            title={job.paused ? t("compress.jobs.resume") : t("compress.jobs.pause")}
            subtitle={job.paused ? t("compress.job.resumeHint") : t("compress.job.pauseHint")}
            onClick={() => void pause()}
            testId="job-pause"
          />
        </Group>
      )}

      <Group title={t("compress.job.items")} testId="job-items">
        {!items ? (
          <Block role="status">
            <Spinner className="size-4 text-muted-foreground" />
          </Block>
        ) : (
          items.map((it) => <ItemRow key={it.id} item={it} onOpen={() => setItem(it.id)} />)
        )}
      </Group>

      {running && !readOnly && !job.auto && (
        <Group title={t("compress.job.stop")} footnote={t("compress.jobs.cancelBody")}>
          <ListRow icon={XIcon} tone="danger" title={t("compress.job.cancel")} onClick={() => setConfirm(true)} testId="job-cancel" />
        </Group>
      )}

      <ItemSheet item={items?.find((i) => i.id === item) ?? null} readOnly={readOnly} onClose={() => setItem(null)} onChanged={load} />
      <ConfirmSheet
        open={confirm}
        title={t("compress.jobs.cancelTitle")}
        body={t("compress.jobs.cancelBody")}
        action={t("compress.job.cancel")}
        onClose={() => setConfirm(false)}
        onConfirm={async () => {
          try {
            await cancelJob(job.id)
            toast.success(t("compress.jobs.cancelled"))
            void refreshCompress()
          } catch {
            toast.error(t("compress.actionFailed"))
          }
        }}
      />
    </>
  )
}

/** no_space is a wait, not a failure (0.14.0): the replace (ready) or the encode (queued) runs once there is room. */
const isWaiting = (item: CItem) => item.reason === "no_space" && (item.state === "ready" || item.state === "queued")

function useItemLines(item: CItem) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const waiting = isWaiting(item)
  const reason = waiting ? "" : item.reason ? (item.state === "skipped" ? t(skipKey(item.reason), { count: 1 }) : t(failKey(item.reason))) : ""
  const state = waiting ? t("compress.item.state.waiting") : t(`compress.item.state.${item.state}`, { defaultValue: item.state })
  const saving = item.outSize !== undefined && item.size ? 1 - item.outSize / item.size : null
  const size =
    item.outSize !== undefined
      ? t("compress.item.sizes", { from: formatBytes(item.size, lang), to: formatBytes(item.outSize, lang), saving: percent(saving ?? 0, lang) })
      : formatBytes(item.size, lang)
  return { state, reason, size }
}

/** An item of a job: name, state with reason, sizes, quality; opens its sheet. */
function ItemRow({ item, onOpen }: { item: CItem; onOpen: () => void }) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const { state, reason, size } = useItemLines(item)
  const line = [
    state,
    reason,
    item.state === "encoding" && item.progress !== undefined ? percent(item.progress, lang) : "",
    size,
    item.q !== undefined ? t("compress.item.q", { q: item.q }) : "",
    item.vmaf ? t("compress.item.vmaf", { mean: item.vmaf.mean, low: item.vmaf.low, mode: t(`compress.item.vmafMode.${item.vmaf.mode}`, { defaultValue: item.vmaf.mode }) }) : "",
  ]
    .filter(Boolean)
    .join(" · ")
  return (
    <div data-testid="job-item" data-state={item.state}>
      <ListRow title={item.name || item.itemId} titleClassName="font-mono text-[0.8125rem]" subtitle={line} mark="chevron" onClick={onOpen} />
      {isWaiting(item) && (
        <Block className="pt-0">
          <NoSpace item={item} />
        </Block>
      )}
    </div>
  )
}

/** An item's sheet: what happened to it, then what can be done (log, metadata, Restore), Empty now alone at the end. */
function ItemSheet({ item, readOnly, onClose, onChanged }: { item: CItem | null; readOnly: boolean; onClose: () => void; onChanged: () => void }) {
  const { t } = useTranslation()
  return (
    <Sheet
      open={!!item}
      onClose={onClose}
      title={item?.name || item?.itemId || ""}
      titleClassName="font-mono text-base"
      subtitle={item ? t(`compress.item.state.${item.state}`, { defaultValue: item.state }) : null}
      testId="item-sheet"
    >
      {item && <ItemBody item={item} readOnly={readOnly} onClose={onClose} onChanged={onChanged} />}
    </Sheet>
  )
}

function ItemBody({ item, readOnly, onClose, onChanged }: { item: CItem; readOnly: boolean; onClose: () => void; onChanged: () => void }) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const { reason, size } = useItemLines(item)
  const [log, setLog] = useState(false)
  const [purge, setPurge] = useState(false)
  const inTrash = IN_TRASH_STATES.includes(item.state) && !readOnly
  const metaShown = !!item.outFingerprint && ["replaced", "restored", "purged", "ready", "replacing"].includes(item.state)

  const report = (ans: BatchAnswer, ok: string) => {
    const errors = Object.values(ans.items).filter((v) => v.error)
    if (errors.length) toast.error(t("compress.trash.refused", { count: errors.length, reason: t(`compress.trash.refusal.${errors[0].error}`, { defaultValue: errors[0].error }) }))
    else toast.success(ok)
    void refreshCompress()
    onChanged()
  }

  return (
    <>
      <Group title={t("compress.item.details")} footnote={item.metaSidecar ? t("compress.item.metaSaved") : undefined}>
        {reason && <ListRow title={t("compress.item.why")} value={reason} />}
        <ListRow title={t("compress.item.size")} value={size} />
        {item.q !== undefined && <ListRow title={t("compress.item.quality")} value={t("compress.item.q", { q: item.q })} />}
        {item.vmaf && (
          <ListRow
            title="VMAF"
            value={t("compress.item.vmaf", { mean: item.vmaf.mean, low: item.vmaf.low, mode: t(`compress.item.vmafMode.${item.vmaf.mode}`, { defaultValue: item.vmaf.mode }) }).replace(/^VMAF /, "")}
          />
        )}
        {item.encodeMs !== undefined && (
          <ListRow
            title={t("compress.item.time")}
            value={t("compress.item.timings", { encode: Math.round(item.encodeMs / 100) / 10, verify: Math.round((item.verifyMs ?? 0) / 100) / 10 })}
          />
        )}
        {item.purgeAfter && inTrash && <ListRow title={t("compress.history.inTrash")} value={t("compress.trash.until", { date: formatDateTime(item.purgeAfter, lang) })} />}
        {isWaiting(item) && (
          <Block>
            <NoSpace item={item} />
          </Block>
        )}
      </Group>

      {(item.logAvailable || metaShown || inTrash) && (
        <Group>
          {item.logAvailable && <ListRow icon={FileTextIcon} title={t("compress.item.log")} subtitle={t("compress.item.logHint")} onClick={() => setLog(true)} testId="item-log" />}
          {metaShown && <ListRow icon={DownloadSimpleIcon} title={t("compress.item.meta")} subtitle={t("compress.item.metaHint")} href={metaUrl(item.id)} download testId="item-meta" />}
          {inTrash && (
            <ListRow
              icon={ArrowCounterClockwiseIcon}
              title={item.state === "restored" ? t("compress.trash.restoreAgain") : t("compress.trash.restore")}
              subtitle={item.state === "restored" ? t("compress.trash.restoreAgainHint") : t("compress.trash.restoreHint")}
              testId="item-restore"
              onClick={async () => {
                try {
                  report(await restoreItems([item.id]), t("compress.trash.restored"))
                  onClose()
                } catch {
                  toast.error(t("compress.actionFailed"))
                }
              }}
            />
          )}
        </Group>
      )}

      {inTrash && (
        <Group title={t("compress.trash.emptyNowGroup")} footnote={t("compress.trash.emptyNowBody", { name: item.name ?? "" })}>
          <ListRow icon={TrashIcon} tone="danger" title={t("compress.trash.emptyNow")} onClick={() => setPurge(true)} testId="item-purge" />
        </Group>
      )}

      <LogDialog item={log ? item : null} onClose={() => setLog(false)} />
      <ConfirmSheet
        open={purge}
        title={t("compress.trash.emptyNowTitle")}
        body={t("compress.trash.emptyNowBody", { name: item.name ?? "" })}
        action={t("compress.trash.emptyNow")}
        onClose={() => setPurge(false)}
        onConfirm={async () => {
          try {
            report(await purgeItems([item.id]), t("compress.trash.purged", { count: 1 }))
            onClose()
          } catch {
            toast.error(t("compress.actionFailed"))
          }
        }}
      />
    </>
  )
}

/**
 * The owner's weekend plan (0.14.0): before a big job, the whole library's estimate in one answer (the server's totals,
 * no pages): how many videos, the size now and after, what is skipped and why, and whether the NAS has room for the
 * outputs while the originals wait in the trash. Start opens the usual dialog for every NAS folder.
 */
function LibraryEstimate({ info, folders }: { info: CompressInfo; folders: Record<string, string> }) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const [est, setEst] = useState<Estimate | null>(null)
  const [busy, setBusy] = useState(false)
  const [failed, setFailed] = useState(false)
  const [open, setOpen] = useState<CompressRequest | null>(null)
  const part: Part = useMemo(
    () => ({ target: "nas", select: { folders: Object.keys(folders).sort().map((folderId) => ({ folderId, path: "", recursive: true })) } }),
    [folders]
  )
  const run = async () => {
    setBusy(true)
    setFailed(false)
    try {
      let e = await estimateTotals(part, defaultProfile(info))
      for (let i = 0; e.pending > 0 && i < 15; i++) {
        setEst(e)
        await new Promise((r) => setTimeout(r, 2000))
        e = await estimateTotals(part, defaultProfile(info))
      }
      setEst(e)
    } catch {
      setFailed(true)
    } finally {
      setBusy(false)
    }
  }
  const tot = est?.totals
  return (
    <Group title={t("compress.library.title")} footnote={t("compress.library.hint")} testId="compress-library">
      {tot && (
        <Block aria-live="polite">
          <p className="text-[0.9375rem] font-medium tabular-nums" data-testid="library-summary">
            {tot.encode > 0
              ? t("compress.library.summary", {
                  count: tot.encode,
                  total: formatNumber(tot.items, lang),
                  encode: formatNumber(tot.encode, lang),
                  from: formatBytes(tot.size, lang),
                  to: formatBytes(tot.estSize, lang),
                  saved: formatBytes(Math.max(0, tot.size - tot.estSize), lang),
                })
              : t("compress.estimate.nothing")}
          </p>
          {est.pending > 0 && <p className="text-muted-foreground">{t("compress.estimate.pending", { count: est.pending })}</p>}
          {skipList(tot.skip).length > 0 && (
            <ul className="list-disc pl-5 text-muted-foreground" data-testid="library-skips">
              {skipList(tot.skip).map((sk) => (
                <li key={sk.reason}>{t("compress.estimate.skipped", { count: sk.count, reason: t(skipKey(sk.reason), { count: sk.count }) })}</li>
              ))}
            </ul>
          )}
          {tot.encode > 0 && <SpaceNote space={est.space} lang={lang} />}
        </Block>
      )}
      {failed && <ListRow title={t("compress.estimate.failed")} titleClassName="whitespace-normal text-destructive" />}
      <ListRow
        icon={busy ? SpinnerIcon : ArrowsInIcon}
        tone="brand"
        title={tot ? t("compress.library.again") : t("compress.library.estimate")}
        onClick={() => void run()}
        disabled={busy}
        testId="library-estimate"
      />
      {tot && tot.encode > 0 && (
        <ListRow
          icon={ArrowsInIcon}
          tone="brand"
          title={t("compress.library.start")}
          onClick={() => setOpen({ parts: [part], label: t("compress.library.label"), mode: "once" })}
          testId="library-start"
        />
      )}
      <CompressDialog request={open} info={info} onClose={() => setOpen(null)} />
    </Group>
  )
}

function SpinnerIcon({ className }: { className?: string }) {
  return <Spinner className={className} />
}

/** A replace waiting for room on the NAS (or an encode for room in the work folder), with what it needs and what is free. */
function NoSpace({ item }: { item: CItem }) {
  const { t, i18n } = useTranslation()
  const lang = i18n.language
  const sp = item.space
  const work = sp?.where === "work" || item.state === "queued"
  const numbers =
    sp?.needed !== undefined && sp.free !== undefined
      ? t("compress.item.space.numbers", { needed: formatBytes(sp.needed, lang), free: formatBytes(sp.free, lang) })
      : sp?.free !== undefined
        ? t("compress.item.space.free", { free: formatBytes(sp.free, lang) })
        : ""
  return (
    <p className="flex flex-wrap items-center gap-x-2 text-sm" data-testid="item-no-space">
      <HourglassIcon className="size-4 shrink-0 text-warning" />
      <span>{work ? t("compress.item.space.work") : t("compress.item.space.nas")}</span>
      {numbers && <span className="text-muted-foreground tabular-nums">{numbers}</span>}
      {!work && (
        <a
          href="/trash"
          className="underline underline-offset-2"
          onClick={(e) => {
            e.preventDefault()
            navigate("/trash")
          }}
        >
          {t("compress.item.space.openTrash")}
        </a>
      )}
    </p>
  )
}

function LogDialog({ item, onClose }: { item: CItem | null; onClose: () => void }) {
  const { t } = useTranslation()
  const [text, setText] = useState<{ id: string; body: string } | null>(null)
  useEffect(() => {
    if (!item) return
    let stop = false
    fetch(logUrl(item.id), { credentials: "same-origin" })
      .then((r) => (r.ok ? r.text() : Promise.reject(new Error(String(r.status)))))
      .then((body) => !stop && setText({ id: item.id, body }))
      .catch(() => !stop && setText({ id: item.id, body: t("compress.item.logFailed") }))
    return () => {
      stop = true
    }
  }, [item, t])
  const body = item && text?.id === item.id ? text.body : null
  return (
    <Sheet open={!!item} onClose={onClose} title={t("compress.item.log")} subtitle={item?.name ?? ""} testId="log-dialog" size="xl">
      <div className="mt-4">
        {body === null ? (
          <Spinner className="size-5 text-muted-foreground" />
        ) : (
          <pre className="max-h-[60dvh] overflow-auto rounded-xl border bg-card p-3 font-mono text-xs leading-relaxed break-all whitespace-pre-wrap">{body}</pre>
        )}
      </div>
    </Sheet>
  )
}
