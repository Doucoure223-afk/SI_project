<script setup lang="ts">
const icons = {
  grid: ['M3.75 3.75h6.5v6.5h-6.5z', 'M13.75 3.75h6.5v6.5h-6.5z', 'M3.75 13.75h6.5v6.5h-6.5z', 'M13.75 13.75h6.5v6.5h-6.5z'],
  book: ['M4 5.25A2.25 2.25 0 0 1 6.25 3H20v16H6.25A2.25 2.25 0 0 0 4 21.25z', 'M4 5.25v16', 'M8 7h8', 'M8 11h7'],
  shield: ['M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11z', 'm9 12 2 2 4-4'],
  lock: ['M5 11h14v10H5z', 'M8 11V7a4 4 0 1 1 8 0v4', 'M12 15v2'],
  building: ['M3 21h18', 'M5 21V5l7-3 7 3v16', 'M9 9h.01', 'M15 9h.01', 'M9 13h.01', 'M15 13h.01', 'M10 21v-4h4v4'],
  presentation: ['M3 4h18v12H3z', 'M12 16v5', 'M8 21h8', 'm7 12 3-3 2 2 4-4'],
  'user-check': ['M16 21v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2', 'M9.5 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z', 'm16 11 2 2 4-4'],
  info: ['M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z', 'M12 11v5', 'M12 7h.01'],
  users: ['M16 20v-1.5a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4V20', 'M9.5 10.5a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z', 'M17 11a3 3 0 1 0 0-6', 'M21 20v-1.5a4 4 0 0 0-3-3.87'],
  calendar: ['M4 5h16v16H4z', 'M8 3v4', 'M16 3v4', 'M4 10h16', 'M8 14h.01', 'M12 14h.01', 'M16 14h.01', 'M8 18h.01'],
  clipboard: ['M9 4h6', 'M9 3h6v3H9z', 'M7 5H5v16h14V5h-2', 'M8 11h8', 'M8 15h6'],
  chart: ['M3 3v18h18', 'm7 14 4-4 4 3 6-7', 'M17 6h4v4'],
  settings: ['M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z', 'm19.4 15 .1.1 1.4 1.1-1.4 2.4-1.7-.7a8 8 0 0 1-1.6.9L16 20.5h-2.8l-.3-1.8a8 8 0 0 1-1.8-.6l-1.5 1-2-2 1-1.5a8 8 0 0 1-.6-1.8L6.2 13v-2.8l1.8-.3a8 8 0 0 1 .6-1.8l-1-1.5 2-2 1.5 1a8 8 0 0 1 1.8-.6l.3-1.8H16l.3 1.8a8 8 0 0 1 1.8.6l1.5-1 2 2-1 1.5a8 8 0 0 1 .6 1.8l1.8.3V13l-1.8.3a8 8 0 0 1-.8 1.7z'],
  search: ['m20 20-4.5-4.5', 'M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13z'],
  bell: ['M18 9a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9', 'M10 21h4'],
  'chevron-down': ['m7 10 5 5 5-5'],
  'arrow-right': ['M4 12h16', 'm13 5 7 7-7 7'],
  plus: ['M12 5v14', 'M5 12h14'],
  clock: ['M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z', 'M12 6v6l4 2'],
  refresh: ['M20 7v5h-5', 'M4 17v-5h5', 'M5.6 9A7 7 0 0 1 18 6l2 6', 'M18.4 15A7 7 0 0 1 6 18l-2-6'],
  pin: ['M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0z', 'M12 10a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z'],
  menu: ['M4 6h16', 'M4 12h16', 'M4 18h16'],
  close: ['M18 6 6 18', 'M6 6l12 12'],
  'arrow-up-right': ['M7 17 17 7', 'M7 7h10v10'],
  check: ['m5 12 4 4L19 6'],
  dots: ['M5 12h.01', 'M12 12h.01', 'M19 12h.01'],
  'calendar-check': ['M4 5h16v16H4z', 'M8 3v4', 'M16 3v4', 'M4 10h16', 'm8 15 2 2 4-4'],
  'file-text': ['M14 2H6v20h12V8z', 'M14 2v6h6', 'M9 13h6', 'M9 17h6'],
  sparkles: ['m12 3 1.3 5.7L19 10l-5.7 1.3L12 17l-1.3-5.7L5 10l5.7-1.3z', 'm19 14 .7 2.3L22 17l-2.3.7L19 20l-.7-2.3L16 17l2.3-.7z'],
} as const

type IconName = keyof typeof icons

defineProps<{
  name: IconName
  size?: number
}>()
</script>

<template>
  <svg
    :width="size ?? 20"
    :height="size ?? 20"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.7"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <path v-for="(path, index) in icons[name]" :key="index" :d="path" />
  </svg>
</template>
