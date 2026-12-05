/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        background: '#FCFAFB',
        surface: {
          DEFAULT: '#FFFFFF',
          subtle: '#F8F4F6',
          card: '#FFFFFF',
        },
        primary: {
          // Owner-selected "Hong sen nhe" reference: deep pink actions, quiet tinted surfaces.
          // Action aliases keep solid fills and their foreground paired across screens.
          DEFAULT: '#A50064',
          hover: '#870052',
          soft: '#FFF0F7',
          light: '#F95396',
          dark: '#870052',
          active: '#700044',
          action: '#A50064',
          'action-hover': '#870052',
          'action-active': '#700044',
          'on-action': '#FFFFFF',
        },
        ink: {
          DEFAULT: '#251B23',
          secondary: '#655760',
          muted: '#75656F',
          faint: '#DFD2DB',
        },
        border: {
          DEFAULT: '#EADDE5',
          subtle: '#F3EAF0',
          focus: '#A50064',
        },
        accent: {
          DEFAULT: '#A82E14',
          soft: '#FFF2E1',
          hover: '#A82E14',
          warm: '#FFC98F',
          warmSoft: '#FFF2E1',
          warmDark: '#A82E14',
        },
        status: {
          'success-soft': '#EAF7EF', 'success-border': '#B9DDC8',
          'warning-soft': '#FFF4D6', 'warning-border': '#E7CCA0',
          'error-soft': '#FDECEC', 'error-border': '#EDBFBF',
          'info-soft': '#EDF3FF', 'info-border': '#C3D5EE',
          'inactive-soft': '#F4F4F4', 'inactive-border': '#DFD2DB',
          success: '#18794E',
          successSoft: '#EAF7EF',
          warning: '#9A5B00',
          warningSoft: '#FFF4D6',
          error: '#C62828',
          errorSoft: '#FDECEC',
          info: '#1D5FD2',
          infoSoft: '#EDF3FF',
          inactive: '#75656F',
          inactiveSoft: '#F4F4F4',
        },
      },
      fontFamily: {
        sans: [
          'Momo Trust Sans',
          '-apple-system',
          'BlinkMacSystemFont',
          'Segoe UI',
          'Roboto',
          'sans-serif',
        ],
        display: ['Momo Trust Display', 'Momo Trust Sans', 'Segoe UI', 'sans-serif'],
      },
      borderRadius: {
        control: '8px',
        card: '12px',
        panel: '16px',
        container: '12px',
      },
      boxShadow: {
        soft: '0 2px 8px -1px rgba(37, 27, 35, 0.05), 0 1px 3px -1px rgba(37, 27, 35, 0.03)',
        card: '0 4px 16px -2px rgba(37, 27, 35, 0.06), 0 2px 6px -1px rgba(37, 27, 35, 0.03)',
        elevated: '0 12px 32px -4px rgba(37, 27, 35, 0.1), 0 4px 12px -2px rgba(37, 27, 35, 0.04)',
      },
    },
  },
  plugins: [],
};
