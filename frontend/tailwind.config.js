/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        background: '#F7F9F7',
        surface: {
          DEFAULT: '#FFFFFF',
          subtle: '#F0F4F2',
          card: '#FFFFFF',
        },
        primary: {
          DEFAULT: '#26766D',
          hover: '#1C625A',
          soft: '#DDEFE9',
          light: '#358A80',
          dark: '#164F48',
          active: '#164F48',
        },
        ink: {
          DEFAULT: '#243431',
          secondary: '#52645E',
          muted: '#65756F',
          faint: '#D4DDD8',
        },
        border: {
          DEFAULT: '#E5ECE8',
          subtle: '#EEF3F0',
          focus: '#26766D',
        },
        accent: {
          DEFAULT: '#9A6530',
          soft: '#F6EFE6',
          hover: '#7C4D21',
          warm: '#D5AA77',
          warmSoft: '#F6EFE6',
          warmDark: '#AA7B43',
        },
        status: {
          'success-soft': '#E2F3EA', 'success-border': '#B9DDC8',
          'warning-soft': '#FFF3DC', 'warning-border': '#E7CCA0',
          'error-soft': '#FDECEC', 'error-border': '#EDBFBF',
          'info-soft': '#EAF1FB', 'info-border': '#C3D5EE',
          'inactive-soft': '#EFF2F1', 'inactive-border': '#D4DDD8',
          success: '#196C50',
          successSoft: '#DDF4EC',
          warning: '#9A5A00',
          warningSoft: '#FEF3C7',
          error: '#DC2626',
          errorSoft: '#FEE2E2',
          info: '#2563EB',
          infoSoft: '#DBEAFE',
          inactive: '#64748B',
          inactiveSoft: '#F1F5F9',
        },
      },
      fontFamily: {
        sans: [
          'Be Vietnam Pro',
          'Inter',
          '-apple-system',
          'BlinkMacSystemFont',
          'Segoe UI',
          'Roboto',
          'sans-serif',
        ],
      },
      borderRadius: {
        control: '8px',
        card: '12px',
        panel: '16px',
        container: '12px',
      },
      boxShadow: {
        soft: '0 2px 8px -1px rgba(36, 52, 49, 0.05), 0 1px 3px -1px rgba(36, 52, 49, 0.03)',
        card: '0 4px 16px -2px rgba(36, 52, 49, 0.06), 0 2px 6px -1px rgba(36, 52, 49, 0.03)',
        elevated: '0 12px 32px -4px rgba(36, 52, 49, 0.1), 0 4px 12px -2px rgba(36, 52, 49, 0.04)',
      },
    },
  },
  plugins: [],
};
