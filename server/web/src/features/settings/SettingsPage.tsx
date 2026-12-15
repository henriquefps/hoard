import { GearSixIcon, SignOutIcon } from "@phosphor-icons/react"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { ChoiceRow, ConfirmSheet, Group, GroupedPage, Intro, ListRow } from "@/components/grouped"
import { isLanguage, LANGUAGES, setLanguage } from "@/i18n"
import type { Session } from "@/lib/api"
import { PALETTE_SWATCHES, PALETTES, setPalette, setTheme, THEMES, usePalette, useTheme } from "@/lib/theme"

/**
 * Settings (/settings), a grouped page: how the gallery looks in this browser (theme, palette), its language, the server
 * (version, the setup page), and Sign out alone at the end.
 */
export function SettingsPage({ session, onSignOut }: { session: Session; onSignOut: () => Promise<void> }) {
  const { t, i18n } = useTranslation()
  const theme = useTheme()
  const palette = usePalette()
  const [confirm, setConfirm] = useState(false)
  return (
    <GroupedPage testId="settings">
      <h1 className="mx-0.5 mb-1 text-lg font-semibold">{t("account.menu")}</h1>
      <Intro>{t("settings.intro")}</Intro>

      <Group title={t("theme.label")} role="radiogroup" footnote={t("settings.browserOnly")}>
        {THEMES.map((o) => (
          <ChoiceRow key={o} title={t(`theme.${o}`)} subtitle={t(`settings.theme.${o}`)} checked={theme === o} onSelect={() => setTheme(o)} />
        ))}
      </Group>

      <Group title={t("theme.palette")} role="radiogroup" footnote={t("settings.paletteHint")}>
        {PALETTES.map((o) => (
          <ChoiceRow
            key={o}
            title={t(`theme.palettes.${o}`)}
            checked={palette === o}
            onSelect={() => setPalette(o)}
            extra={<span aria-hidden className="size-4 shrink-0 rounded-full border" style={{ backgroundColor: PALETTE_SWATCHES[o] }} />}
          />
        ))}
      </Group>

      <Group title={t("account.language")} role="radiogroup" footnote={t("settings.languageHint")}>
        {LANGUAGES.map((l) => (
          <ChoiceRow key={l} title={t(`languages.${l}`)} checked={i18n.language === l} onSelect={() => isLanguage(l) && setLanguage(l)} />
        ))}
      </Group>

      <Group title={t("settings.server")}>
        <ListRow title={t("settings.version")} value={session.version} />
        <ListRow icon={GearSixIcon} title={t("account.setup")} subtitle={t("settings.setupHint")} href="/admin/" mark="external" />
      </Group>

      <Group title={t("settings.session")} footnote={t("settings.signOutHint")}>
        <ListRow icon={SignOutIcon} tone="danger" title={t("account.signOut")} onClick={() => setConfirm(true)} testId="sign-out" />
      </Group>

      <ConfirmSheet
        open={confirm}
        title={t("settings.signOutTitle")}
        body={t("settings.signOutHint")}
        action={t("account.signOut")}
        onClose={() => setConfirm(false)}
        onConfirm={onSignOut}
      />
    </GroupedPage>
  )
}
