import {
  Badge,
  Button,
  createTheme,
  defaultVariantColorsResolver,
  Modal,
  Tooltip,
  type CSSVariablesResolver,
  type MantineColorsTuple,
  type VariantColorsResolver,
} from '@mantine/core'

// As cores vivem em estilo/tokens.css; aqui só são repassadas ao Mantine.
const PIGMENTOS = {
  ouro: { cheia: 'ouro', hover: 'ouro-claro', clara: 'ouro', sobre: 'ouro-tinta' },
  vermelhao: { cheia: 'vermelhao', hover: 'vermelhao-hover', clara: 'vermelhao-claro', sobre: 'ink' },
  verdete: { cheia: 'verdete', hover: 'verdete-hover', clara: 'verdete-claro', sobre: 'ink' },
  lapis: { cheia: 'lapis', hover: 'lapis-hover', clara: 'lapis-claro', sobre: 'ink' },
  murice: { cheia: 'murice', hover: 'murice-hover', clara: 'murice-claro', sobre: 'ink' },
  ambar: { cheia: 'ambar', hover: 'ambar', clara: 'ambar', sobre: 'ouro-tinta' },
  pedra: { cheia: 'paper-3', hover: 'rule', clara: 'ink-2', sobre: 'ink' },
} as const

type Pigmento = keyof typeof PIGMENTOS

const cor = (token: string) => `var(--color-${token})`
const mistura = (token: string, quanto: number) => `color-mix(in oklab, ${cor(token)} ${quanto}%, transparent)`
const ehPigmento = (nome: unknown): nome is Pigmento => typeof nome === 'string' && nome in PIGMENTOS

const tupla = (token: string) => Array.from({ length: 10 }, () => cor(token)) as unknown as MantineColorsTuple

const coresDasVariantes: VariantColorsResolver = (entrada) => {
  const nome = entrada.color ?? entrada.theme.primaryColor
  if (!ehPigmento(nome)) {
    return defaultVariantColorsResolver(entrada)
  }
  const p = PIGMENTOS[nome]
  switch (entrada.variant) {
    case 'filled':
      return { background: cor(p.cheia), hover: cor(p.hover), color: cor(p.sobre), border: '1px solid transparent' }
    case 'light':
      return {
        background: mistura(p.cheia, nome === 'ouro' || nome === 'ambar' ? 16 : 32),
        hover: mistura(p.cheia, nome === 'ouro' || nome === 'ambar' ? 26 : 50),
        color: cor(p.clara),
        border: '1px solid transparent',
      }
    case 'outline':
      return { background: 'transparent', hover: mistura(p.cheia, 22), color: cor(p.clara), border: `1px solid ${cor(p.clara)}` }
    case 'subtle':
      return { background: 'transparent', hover: cor('paper-3'), color: cor(p.clara), border: '1px solid transparent' }
    case 'default':
      return { background: 'transparent', hover: cor('paper-3'), color: cor('ink'), border: `1px solid ${cor('rule-forte')}` }
    default:
      return defaultVariantColorsResolver(entrada)
  }
}

export const variaveisDoTema: CSSVariablesResolver = () => {
  const variaveis: Record<string, string> = {
    '--mantine-color-body': cor('paper'),
    '--mantine-color-text': cor('ink'),
    '--mantine-color-dimmed': cor('muted'),
    '--mantine-color-bright': cor('ink'),
    '--mantine-color-placeholder': cor('apagado'),
    '--mantine-color-anchor': cor('ouro'),
    '--mantine-color-default': cor('paper-2'),
    '--mantine-color-default-hover': cor('paper-3'),
    '--mantine-color-default-color': cor('ink'),
    '--mantine-color-default-border': cor('rule'),
    '--mantine-color-error': cor('vermelhao-claro'),
    '--mantine-color-disabled': cor('paper-3'),
    '--mantine-color-disabled-color': cor('muted'),
    '--mantine-color-disabled-border': cor('rule'),
  }
  for (const [nome, p] of Object.entries(PIGMENTOS)) {
    variaveis[`--mantine-color-${nome}-filled`] = cor(p.cheia)
    variaveis[`--mantine-color-${nome}-filled-hover`] = cor(p.hover)
    variaveis[`--mantine-color-${nome}-text`] = cor(p.clara)
    variaveis[`--mantine-color-${nome}-light-color`] = cor(p.clara)
    variaveis[`--mantine-color-${nome}-outline`] = cor(p.clara)
    variaveis[`--mantine-color-${nome}-light`] = mistura(p.cheia, 16)
    variaveis[`--mantine-color-${nome}-light-hover`] = mistura(p.cheia, 24)
  }
  return { variables: {}, light: variaveis, dark: variaveis }
}

export const tema = createTheme({
  primaryColor: 'ouro',
  colors: {
    dark: ['ink', 'ink-2', 'muted', 'apagado', 'rule', 'paper-3', 'paper-2', 'paper', 'fundo', 'carvao'].map(
      cor,
    ) as unknown as MantineColorsTuple,
    ...(Object.fromEntries(Object.entries(PIGMENTOS).map(([nome, p]) => [nome, tupla(p.cheia)])) as Record<
      Pigmento,
      MantineColorsTuple
    >),
  },
  variantColorResolver: coresDasVariantes,
  defaultRadius: 'var(--radius-card)',
  fontFamily: 'var(--font-body)',
  fontFamilyMonospace: 'var(--font-codigo)',
  headings: { fontFamily: 'var(--font-display)', fontWeight: '600' },
  fontSizes: {
    xs: 'var(--text-xs)',
    sm: 'var(--text-sm)',
    md: 'var(--text-md)',
    lg: 'var(--text-lg)',
    xl: 'var(--text-xl)',
  },
  cursorType: 'pointer',
  respectReducedMotion: true,
  components: {
    Button: Button.extend({ defaultProps: { fw: 600 } }),
    Badge: Badge.extend({ defaultProps: { variant: 'light', tt: 'none', fw: 600, radius: 'var(--radius-card)' } }),
    Modal: Modal.extend({ defaultProps: { closeButtonProps: { 'aria-label': 'Fechar' } } }),
    Tooltip: Tooltip.extend({ defaultProps: { events: { hover: true, focus: true, touch: true } } }),
  },
})
