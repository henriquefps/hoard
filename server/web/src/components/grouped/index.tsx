import { ArrowUpRightIcon, CaretRightIcon, CheckIcon } from "@phosphor-icons/react"
import { Dialog as DialogPrimitive } from "radix-ui"
import { Children, type ComponentProps, type ComponentType, type ReactNode, useId, useState } from "react"
import { useTranslation } from "react-i18next"
import { Button } from "@/components/ui/button"
import { Spinner } from "@/components/ui/spinner"
import { cn } from "@/lib/utils"

/*
 * Grouped pages, rows and sheets (hfps kit settings/GUIDE.md, as Orca Agents' phone app): a page is a scrolling column
 * on the background with an intro line, then groups; a group is an eyebrow, one card of rows with inset hairlines, a
 * footnote. Navigation and action rows have a 20px icon; choice, switch and info rows none. The destructive action is
 * alone in the last group. Sheets have the same body: bottom sheets on phones, centred dialogs from 640px.
 */

type DataAttrs = { [key: `data-${string}`]: string | number | boolean | undefined }

/** A grouped page: one scrolling column on the background, at most ~640px wide. */
export function GroupedPage({ children, testId, className }: { children: ReactNode; testId?: string; className?: string }) {
  return (
    <div className={cn("min-h-0 flex-1 overflow-y-auto overscroll-contain bg-background", className)} data-testid={testId}>
      <div className="mx-auto flex w-full max-w-2xl flex-col px-4 pt-4 pb-8">{children}</div>
    </div>
  )
}

/** The line above the groups saying what the page (or sheet) is for. */
export function Intro({ children, className }: { children: ReactNode; className?: string }) {
  return <p className={cn("mx-0.5 text-sm text-muted-foreground", className)}>{children}</p>
}

/** A group: its eyebrow, the card of rows, a footnote under it. Nothing when it has no rows. */
export function Group({
  title,
  footnote,
  children,
  testId,
  role,
  label,
  className,
  ...data
}: {
  title?: ReactNode
  footnote?: ReactNode
  children: ReactNode
  testId?: string
  /** "radiogroup" for a group of ChoiceRows. */
  role?: "radiogroup"
  label?: string
  className?: string
} & DataAttrs) {
  const id = useId()
  if (Children.toArray(children).length === 0) return null
  return (
    <section className={cn("flex flex-col", className)} aria-labelledby={title ? id : undefined} aria-label={title ? undefined : label} data-testid={testId} {...data}>
      {title ? (
        <h2 id={id} className="eyebrow mx-[15px] mt-5 mb-1.5">
          {title}
        </h2>
      ) : (
        <span className="mt-4" />
      )}
      <div className="grouped-list" role={role} aria-labelledby={role && title ? id : undefined}>
        {children}
      </div>
      {footnote && <div className="mx-[15px] mt-1.5 text-[0.8125rem] leading-[1.125rem] text-muted-foreground">{footnote}</div>}
    </section>
  )
}

const ROW = "flex min-h-12 w-full items-center gap-3 px-[15px] py-2 text-left text-[0.9375rem] outline-none"
const PRESS = "transition-colors hover:bg-muted/60 active:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50 focus-visible:ring-inset disabled:pointer-events-none disabled:opacity-50"

function Text({ title, subtitle, titleClassName, children }: { title: ReactNode; subtitle?: ReactNode; titleClassName?: string; children?: ReactNode }) {
  return (
    <span className="flex min-w-0 flex-1 flex-col">
      <span className={cn("truncate", titleClassName)}>{title}</span>
      {subtitle && <span className="text-[0.8125rem] leading-[1.125rem] break-words text-muted-foreground">{subtitle}</span>}
      {children}
    </span>
  )
}

/**
 * Navigation, action and info rows. `icon` for navigation and action rows only; `value` is the current value (muted,
 * right); the mark: a chevron for a page or sheet of the app (`mark="chevron"`), an arrow for what leaves it
 * (`mark="external"`), nothing for an action done here. `tone`: "danger" (red, the destructive row) or "brand".
 */
export function ListRow({
  icon: RowIcon,
  title,
  subtitle,
  value,
  badge,
  mark,
  tone,
  onClick,
  href,
  download,
  disabled,
  testId,
  titleClassName,
  trailing,
  children,
  ...data
}: {
  icon?: ComponentType<{ className?: string }>
  title: ReactNode
  subtitle?: ReactNode
  value?: ReactNode
  badge?: ReactNode
  mark?: "chevron" | "external"
  tone?: "danger" | "brand"
  onClick?: () => void
  href?: string
  download?: boolean
  disabled?: boolean
  testId?: string
  titleClassName?: string
  /** After the value (a small control that is not the row's own action). */
  trailing?: ReactNode
  /** Under the title and subtitle (a progress bar). */
  children?: ReactNode
} & DataAttrs) {
  const inner = (
    <>
      {RowIcon && <RowIcon className={cn("size-5 shrink-0", tone === "danger" ? "text-destructive" : tone === "brand" ? "text-primary" : "text-muted-foreground")} />}
      <Text title={title} subtitle={subtitle} titleClassName={titleClassName}>
        {children}
      </Text>
      {badge}
      {value !== undefined && value !== null && value !== "" && (
        <span className="max-w-[50%] shrink-0 truncate text-right text-[0.9375rem] text-muted-foreground tabular-nums">{value}</span>
      )}
      {trailing}
      {mark === "chevron" && <CaretRightIcon className="size-4 shrink-0 text-muted-foreground" aria-hidden />}
      {mark === "external" && <ArrowUpRightIcon className="size-4 shrink-0 text-muted-foreground" aria-hidden />}
    </>
  )
  const cls = cn(ROW, tone === "danger" && "text-destructive", tone === "brand" && "text-primary")
  const attrs = { "data-testid": testId, "data-icon-row": RowIcon ? "" : undefined, ...data }
  if (href !== undefined) {
    return (
      <a href={href} download={download} className={cn(cls, PRESS)} {...attrs}>
        {inner}
      </a>
    )
  }
  if (onClick) {
    return (
      <button type="button" onClick={onClick} disabled={disabled} className={cn(cls, PRESS)} {...attrs}>
        {inner}
      </button>
    )
  }
  return (
    <div className={cls} {...attrs}>
      {inner}
    </div>
  )
}

/** Free content in a group (a note with numbers, a field): the row's padding, no target. */
export function Block({ children, className, ...rest }: ComponentProps<"div">) {
  return (
    <div className={cn("flex flex-col gap-1.5 px-[15px] py-2.5 text-sm", className)} {...rest}>
      {children}
    </div>
  )
}

/** One option of a group (role "radiogroup"): a check at the end of the chosen one, no icon. */
export function ChoiceRow({
  title,
  subtitle,
  checked,
  onSelect,
  testId,
  extra,
}: {
  title: ReactNode
  subtitle?: ReactNode
  checked: boolean
  onSelect: () => void
  testId?: string
  /** Before the check (a palette swatch). */
  extra?: ReactNode
}) {
  return (
    <button type="button" role="radio" aria-checked={checked} onClick={onSelect} className={cn(ROW, PRESS)} data-testid={testId}>
      <Text title={title} subtitle={subtitle} />
      {extra}
      <CheckIcon weight="bold" className={cn("size-[1.15rem] shrink-0 text-primary", !checked && "invisible")} aria-hidden />
    </button>
  )
}

/** On/off: the whole row toggles the switch at its end; no icon. */
export function SwitchRow({
  title,
  subtitle,
  checked,
  onChange,
  disabled,
  testId,
}: {
  title: ReactNode
  subtitle?: ReactNode
  checked: boolean
  onChange: (on: boolean) => void
  disabled?: boolean
  testId?: string
}) {
  return (
    <button type="button" role="switch" aria-checked={checked} disabled={disabled} onClick={() => onChange(!checked)} className={cn(ROW, PRESS)} data-testid={testId}>
      <Text title={title} subtitle={subtitle} />
      <span aria-hidden className={cn("relative h-[1.625rem] w-11 shrink-0 rounded-full transition-colors", checked ? "bg-primary" : "bg-input dark:bg-muted-foreground/40")}>
        <span
          className={cn(
            "absolute top-[3px] left-[3px] size-5 rounded-full shadow-sm transition-transform motion-reduce:transition-none",
            checked ? "translate-x-[1.125rem] bg-primary-foreground" : "bg-white"
          )}
        />
      </span>
    </button>
  )
}

/**
 * A sheet: title and subtitle at the top, then grouped rows on the background. A bottom sheet on phones (a grab
 * handle, rounded top), a centred dialog from 640px.
 */
export function Sheet({
  open,
  onClose,
  title,
  subtitle,
  children,
  testId,
  size = "md",
  titleClassName,
}: {
  open: boolean
  onClose: () => void
  title: ReactNode
  subtitle?: ReactNode
  children: ReactNode
  testId?: string
  size?: "md" | "lg" | "xl"
  titleClassName?: string
}) {
  return (
    <DialogPrimitive.Root open={open} onOpenChange={(o) => !o && onClose()}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="fixed inset-0 isolate z-50 bg-black/40 duration-150 data-open:animate-in data-open:fade-in-0 data-closed:animate-out data-closed:fade-out-0 sm:bg-black/20" />
        <DialogPrimitive.Content
          data-testid={testId}
          {...(subtitle ? {} : { "aria-describedby": undefined })}
          className={cn(
            "fixed z-50 flex flex-col overflow-y-auto overscroll-contain bg-background text-foreground outline-none",
            "inset-x-0 bottom-0 max-h-[88dvh] rounded-t-2xl px-4 pt-2 pb-[calc(env(safe-area-inset-bottom)+1rem)]",
            "duration-200 data-open:animate-in data-open:slide-in-from-bottom data-closed:animate-out data-closed:slide-out-to-bottom",
            "sm:inset-x-auto sm:top-1/2 sm:bottom-auto sm:left-1/2 sm:max-h-[calc(100dvh-2rem)] sm:w-[calc(100%-2rem)] sm:-translate-x-1/2 sm:-translate-y-1/2 sm:rounded-xl sm:pt-5 sm:pb-5 sm:ring-1 sm:ring-foreground/10",
            "sm:data-open:slide-in-from-bottom-0 sm:data-open:fade-in-0 sm:data-open:zoom-in-95 sm:data-closed:slide-out-to-bottom-0 sm:data-closed:fade-out-0",
            size === "md" ? "sm:max-w-md" : size === "lg" ? "sm:max-w-lg" : "sm:max-w-3xl"
          )}
        >
          <div aria-hidden className="mx-auto mt-0.5 mb-2 h-1 w-9 shrink-0 rounded-full bg-muted-foreground/30 sm:hidden" />
          <DialogPrimitive.Title className={cn("mx-0.5 mt-1 text-[1.0625rem] font-semibold break-words", titleClassName)}>{title}</DialogPrimitive.Title>
          {subtitle && <DialogPrimitive.Description className="mx-0.5 mt-0.5 text-[0.8125rem] text-muted-foreground">{subtitle}</DialogPrimitive.Description>}
          {children}
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  )
}

/** A sheet's buttons: cancel first, the action last, right-aligned. */
export function SheetActions({ children }: { children: ReactNode }) {
  return <div className="mt-5 flex flex-wrap justify-end gap-2 [&>button]:min-h-11">{children}</div>
}

/**
 * A confirmation: title, what happens, Cancel and the action (a filled red button when it destroys something).
 */
export function ConfirmSheet({
  open,
  title,
  body,
  action,
  destructive = true,
  onConfirm,
  onClose,
}: {
  open: boolean
  title: ReactNode
  body: ReactNode
  action: string
  destructive?: boolean
  onConfirm: () => Promise<void> | void
  onClose: () => void
}) {
  const { t } = useTranslation()
  const [busy, setBusy] = useState(false)
  return (
    <Sheet open={open} onClose={onClose} title={title} testId="confirm-dialog">
      <p className="mx-0.5 mt-3 text-[0.9375rem]">{body}</p>
      <SheetActions>
        <Button variant="outline" onClick={onClose}>
          {t("common.cancel")}
        </Button>
        <DestructiveButton
          destructive={destructive}
          busy={busy}
          data-testid="confirm-action"
          onClick={async () => {
            setBusy(true)
            try {
              await onConfirm()
            } finally {
              setBusy(false)
              onClose()
            }
          }}
        >
          {action}
        </DestructiveButton>
      </SheetActions>
    </Sheet>
  )
}

/** The filled red button of a destructive confirmation (or the primary one when `destructive` is false). */
export function DestructiveButton({
  destructive = true,
  busy,
  disabled,
  children,
  onClick,
  ...rest
}: { destructive?: boolean; busy?: boolean; disabled?: boolean; children: ReactNode; onClick: () => void } & DataAttrs) {
  return (
    <Button
      className={cn(destructive && "bg-destructive text-white hover:bg-destructive/90 dark:text-background")}
      disabled={busy || disabled}
      onClick={onClick}
      {...rest}
    >
      {busy && <Spinner data-icon="inline-start" />}
      {children}
    </Button>
  )
}
