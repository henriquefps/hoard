import {
  ArrowsInIcon,
  CaretDownIcon,
  DevicesIcon,
  DeviceMobileIcon,
  DotsThreeIcon,
  FolderOpenIcon,
  FolderSimpleIcon,
  HardDrivesIcon,
} from "@phosphor-icons/react"
import { useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { Group, GroupedPage, Intro, ListRow, Sheet, SwitchRow } from "@/components/grouped"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@/components/ui/empty"
import { Spinner } from "@/components/ui/spinner"
import { api } from "@/lib/api"
import { filtersToSearch, NO_FILTERS, UPLOADS } from "@/lib/filters"
import { formatNumber } from "@/lib/format"
import { navigate } from "@/lib/router"
import { useLibraryState } from "@/lib/store"
import { buildTree, type DirNode } from "@/lib/tree"
import { cn } from "@/lib/utils"
import { type CompressInfo, type Job, sameFolder, type SelFolder, type Target, useCompress } from "@/lib/compress"
import { CompressDialog, type CompressRequest } from "../compress/CompressDialog"

/** What a folder row can ask: compress what is there now, or turn its "Compress automatically" switch. */
interface FolderActions {
  info: CompressInfo | null
  autoJobs: Job[]
  ask: (r: CompressRequest) => void
}

/** The ⋯ of a NAS folder, a directory or a phone backup (ADR 0025 "Triggering"): a sheet with its compress actions. */
function CompressMenu({ actions, target, folder, label }: { actions: FolderActions; target: Target; folder: SelFolder; label: string }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  if (!actions.info) return null
  const autoJob = actions.autoJobs.find((j) => j.target === target && sameFolder(j.select, folder)) ?? null
  const part = { target, select: folder.rootId ? { roots: [folder] } : { folders: [{ ...folder, recursive: true }] } }
  const ask = (r: CompressRequest) => {
    setOpen(false)
    actions.ask(r)
  }
  return (
    <>
      <Button variant="ghost" size="icon" aria-label={t("compress.folderMenu", { name: label })} onClick={() => setOpen(true)} data-testid="folder-menu">
        <DotsThreeIcon weight="bold" />
      </Button>
      <Sheet open={open} onClose={() => setOpen(false)} title={label} subtitle={t(`compress.targetName.${target}`)} testId="folder-sheet">
        <Group>
          <ListRow
            icon={ArrowsInIcon}
            title={t("compress.actionFolder")}
            subtitle={t("folders.compressHint")}
            onClick={() => ask({ parts: [part], label, mode: "once", target })}
            testId="compress-folder"
          />
        </Group>
        <Group footnote={t("compress.auto.desc")}>
          <SwitchRow
            title={t("compress.auto.switch")}
            subtitle={autoJob ? t("folders.autoOn") : t("folders.autoOff")}
            checked={!!autoJob}
            onChange={() => ask({ parts: [part], label, mode: "auto", autoJob, target })}
            testId="compress-auto"
          />
        </Group>
      </Sheet>
    </>
  )
}

interface FolderInfo {
  id: string
  name: string
  state: string
  items: number
  dirs: { path: string; items: number }[]
}

const openInGallery = (id: string, dir: string) => navigate("/", filtersToSearch({ ...NO_FILTERS, folder: { id, dir } }))

function TreeNode({
  folder,
  folderName,
  node,
  depth,
  open,
  toggle,
  actions,
}: {
  folder: string
  folderName: string
  node: DirNode
  depth: number
  open: Set<string>
  toggle: (key: string) => void
  actions: FolderActions
}) {
  const { i18n, t } = useTranslation()
  const key = `${folder}:${node.path}`
  const expanded = open.has(key)
  return (
    <li role="treeitem" aria-expanded={node.children.length ? expanded : undefined} aria-level={depth + 1} aria-selected={false}>
      <div
        className="relative flex min-h-12 items-center gap-1.5 pr-1.5"
        style={{ paddingLeft: 7 + depth * 20 }}
      >
        <span aria-hidden className="absolute top-0 right-0 border-t" style={{ left: 77 + depth * 20 }} />
        {node.children.length ? (
          <button
            type="button"
            onClick={() => toggle(key)}
            aria-label={expanded ? t("folders.collapse", { name: node.name }) : t("folders.expand", { name: node.name })}
            className="grid size-8 shrink-0 place-items-center rounded-md text-muted-foreground hover:bg-muted"
          >
            <CaretDownIcon className={cn("size-4 transition-transform", !expanded && "-rotate-90")} />
          </button>
        ) : (
          <span className="size-8 shrink-0" />
        )}
        <button
          type="button"
          onClick={() => openInGallery(folder, node.path)}
          className="flex min-h-12 min-w-0 flex-1 items-center gap-3 text-left text-[0.9375rem] outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          {expanded ? <FolderOpenIcon className="size-5 shrink-0 text-muted-foreground" /> : <FolderSimpleIcon className="size-5 shrink-0 text-muted-foreground" />}
          <span className="min-w-0 flex-1 truncate">{node.name}</span>
          <span className="text-[0.9375rem] text-muted-foreground tabular-nums">{formatNumber(node.total, i18n.language)}</span>
        </button>
        <CompressMenu actions={actions} target="nas" folder={{ folderId: folder, path: node.path }} label={`${folderName}/${node.path}`} />
      </div>
      {expanded && node.children.length > 0 && (
        <ul role="group">
          {node.children.map((c) => (
            <TreeNode key={c.path} folder={folder} folderName={folderName} node={c} depth={depth + 1} open={open} toggle={toggle} actions={actions} />
          ))}
        </ul>
      )}
    </li>
  )
}

/** The NAS folders the server indexes, as a tree with item counts; a directory opens the gallery filtered to it. */
export function FoldersPage() {
  const { t, i18n } = useTranslation()
  const { library } = useLibraryState()
  const [data, setData] = useState<{ folders: FolderInfo[]; uploads: number } | null>(null)
  const [failed, setFailed] = useState(false)
  const [open, setOpen] = useState<Set<string>>(new Set())
  const { info, roots, tick } = useCompress()
  const [autoJobs, setAutoJobs] = useState<Job[]>([])
  const [request, setRequest] = useState<CompressRequest | null>(null)
  const actions: FolderActions = { info, autoJobs, ask: setRequest }

  // The folders compressed automatically (their switch's state), again after each change.
  useEffect(() => {
    if (!info) return
    let stop = false
    api<{ jobs: Job[] }>("/web/compress/jobs?auto=true&limit=100")
      .then((d) => !stop && setAutoJobs(d.jobs.filter((j) => j.state !== "cancelled")))
      .catch(() => {})
    return () => {
      stop = true
    }
  }, [info, tick])

  // Reload when the library changes (a walk added items).
  useEffect(() => {
    api<{ folders: FolderInfo[]; uploads: number }>("/web/folders")
      .then((d) => {
        setData(d)
        setFailed(false)
      })
      .catch(() => setFailed(true))
  }, [library.cursor])

  const trees = useMemo(() => data?.folders.map((f) => ({ f, root: buildTree(f.dirs) })) ?? [], [data])
  const toggle = (key: string) =>
    setOpen((prev) => {
      const next = new Set(prev)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })

  if (!data) {
    return (
      <div className="grid flex-1 place-items-center" role="status">
        {failed ? <p className="text-muted-foreground">{t("folders.loadFailed")}</p> : <Spinner className="size-6 text-muted-foreground" />}
      </div>
    )
  }
  if (data.folders.length === 0 && data.uploads === 0 && roots.length === 0) {
    return (
      <Empty className="flex-1">
        <EmptyHeader>
          <EmptyMedia variant="icon">
            <HardDrivesIcon />
          </EmptyMedia>
          <EmptyTitle>{t("folders.emptyTitle")}</EmptyTitle>
          <EmptyDescription>{t("folders.emptyHint")}</EmptyDescription>
        </EmptyHeader>
      </Empty>
    )
  }
  return (
    <GroupedPage testId="folders">
      <h1 className="mx-0.5 mb-1 text-lg font-semibold">{t("nav.folders")}</h1>
      <Intro>{t("folders.intro")}</Intro>
      {trees.length > 0 && (
        <Group title={t("folders.nas")}>
          {trees.map(({ f, root }) => (
            <section key={f.id} aria-labelledby={`folder-${f.id}`} className="relative">
              <div className="flex min-h-12 items-center gap-1.5 pr-1.5 pl-[15px]">
                <button
                  type="button"
                  id={`folder-${f.id}`}
                  onClick={() => openInGallery(f.id, "")}
                  className="flex min-h-12 min-w-0 flex-1 items-center gap-3 text-left text-[0.9375rem] outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                >
                  <HardDrivesIcon className="size-5 shrink-0 text-primary" />
                  <span className="min-w-0 flex-1 truncate font-medium">{f.name || t("folders.unknown")}</span>
                  {f.state !== "ready" && <Badge variant="outline">{t(`folders.state.${f.state}`, { defaultValue: f.state })}</Badge>}
                  <span className="text-muted-foreground tabular-nums">
                    {t("gallery.itemsCount", { count: root.total, formatted: formatNumber(root.total, i18n.language) })}
                  </span>
                </button>
                <CompressMenu actions={actions} target="nas" folder={{ folderId: f.id, path: "" }} label={f.name || t("folders.unknown")} />
              </div>
              {root.children.length > 0 && (
                <ul role="tree" aria-labelledby={`folder-${f.id}`}>
                  {root.children.map((c) => (
                    <TreeNode key={c.path} folder={f.id} folderName={f.name} node={c} depth={0} open={open} toggle={toggle} actions={actions} />
                  ))}
                </ul>
              )}
            </section>
          ))}
        </Group>
      )}
      {data.uploads > 0 && (
        <Group title={t("folders.uploadsGroup")}>
          <ListRow
            icon={DevicesIcon}
            title={t("folders.uploads")}
            value={t("gallery.itemsCount", { count: data.uploads, formatted: formatNumber(data.uploads, i18n.language) })}
            mark="chevron"
            onClick={() => openInGallery(UPLOADS, "")}
          />
        </Group>
      )}
      {roots.length > 0 && info && (
        <Group title={t("folders.backups")} footnote={t("folders.backupsHint")} testId="phone-backups">
          {roots.map((r) => (
            <div key={r.id} className="flex min-h-12 items-center gap-3 pr-1.5 pl-[15px]" data-icon-row="">
              <DeviceMobileIcon className="size-5 shrink-0 text-muted-foreground" />
              <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-[0.9375rem]">{r.device || t("compress.backup.phone")}</span>
                <span className="truncate font-mono text-[0.8125rem] text-muted-foreground">{r.path}</span>
              </span>
              <CompressMenu actions={actions} target="backup" folder={{ rootId: r.id, path: "" }} label={`${r.device || t("compress.backup.phone")} · ${r.path}`} />
            </div>
          ))}
        </Group>
      )}
      {roots.length === 0 && (
        <Group title={t("folders.backups")}>
          <ListRow title={t("folders.backupsLater")} titleClassName="whitespace-normal text-muted-foreground" />
        </Group>
      )}
      <CompressDialog request={request} info={info} onClose={() => setRequest(null)} />
    </GroupedPage>
  )
}
