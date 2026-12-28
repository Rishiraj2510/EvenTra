/**
 * CertificateCard.jsx
 *
 * Renders a certificate based on:
 * - template: { type: "builtin" | "custom", templateId: "classic" | "modern" | "minimal", backgroundImage: string, namePosition: "upper" | "center" | "lower", textColor: "dark" | "light" }
 * - volunteerName: string
 * - eventName: string
 * - date: string
 * - hours?: number | string
 * - isPreviewThumbnail?: boolean (for mini card previews if needed)
 */
import { APP_NAME } from '../../config'

export default function CertificateCard({
  template,
  volunteerName = '[Volunteer Name]',
  eventName = '[Event Name]',
  date = '[Date]',
  hours = 4,
}) {
  const t = template || {
    type: 'builtin',
    templateId: 'classic',
    backgroundImage: '',
    namePosition: 'center',
    textColor: 'dark',
  }

  // -------------------------------------------------------------
  // CUSTOM TEMPLATE RENDERING
  // -------------------------------------------------------------
  if (t.type === 'custom' && t.backgroundImage) {
    const isLightText = t.textColor === 'light'
    const textColorClass = isLightText ? 'text-white' : 'text-slate-900'
    const textSubColorClass = isLightText ? 'text-slate-200' : 'text-slate-600'
    const metaBgClass = isLightText ? 'bg-black/30 border-white/20' : 'bg-white/80 border-black/10'

    // Determine vertical layout for name & text over image
    let justifyClass = 'justify-center'
    if (t.namePosition === 'upper') {
      justifyClass = 'justify-start pt-8 sm:pt-12'
    } else if (t.namePosition === 'lower') {
      justifyClass = 'justify-end pb-8 sm:pb-12'
    }

    return (
      <div
        className="w-full aspect-[1.414/1] max-w-2xl bg-surface-container-lowest rounded-xl shadow-sm border border-outline-variant/30 relative overflow-hidden flex flex-col"
        style={{
          backgroundImage: `url(${t.backgroundImage})`,
          backgroundSize: 'cover',
          backgroundPosition: 'center',
          printColorAdjust: 'exact',
          WebkitPrintColorAdjust: 'exact',
        }}
      >
        <div className={`absolute inset-0 p-6 sm:p-10 flex flex-col items-center text-center ${justifyClass}`}>
          {/* Volunteer Name */}
          <div className="max-w-[90%] z-10">
            <h2
              className={`font-serif italic font-bold tracking-tight text-xl sm:text-3xl md:text-4xl drop-shadow-xs truncate ${textColorClass}`}
            >
              {volunteerName}
            </h2>
            <div className={`w-36 sm:w-48 h-0.5 mx-auto my-2 ${isLightText ? 'bg-white/60' : 'bg-slate-900/60'}`} />
          </div>

          {/* Event and Attribution Text */}
          <div className="max-w-[85%] z-10 flex flex-col items-center">
            <p className={`text-xs sm:text-sm font-medium ${textSubColorClass}`}>
              For dedicated contributions and service to
            </p>
            <p className={`text-sm sm:text-base font-semibold truncate ${textColorClass}`}>
              {eventName}
            </p>
          </div>

          {/* Metadata pill */}
          <div
            className={`mt-4 px-4 py-1.5 rounded-full border backdrop-blur-xs flex items-center gap-4 text-xs font-medium z-10 ${metaBgClass} ${textColorClass}`}
          >
            <span>Date: {date}</span>
            <span>•</span>
            <span>{hours} hours verified</span>
          </div>
        </div>
      </div>
    )
  }

  // -------------------------------------------------------------
  // BUILT-IN TEMPLATES: Classic | Modern | Minimal
  // -------------------------------------------------------------
  const templateId = t.templateId || 'classic'

  const isLight = t.textColor === 'light'
  const posJustify =
    t.namePosition === 'upper'
      ? 'justify-start pt-4'
      : t.namePosition === 'lower'
      ? 'justify-end pb-4'
      : 'justify-center'

  // 1. MODERN TEMPLATE
  if (templateId === 'modern') {
    return (
      <div
        className={`w-full aspect-[1.414/1] rounded-xl border shadow-sm p-6 sm:p-8 relative flex flex-col justify-between overflow-hidden text-left ${
          isLight
            ? 'bg-slate-900 border-slate-700 text-white'
            : 'bg-surface-container-lowest border-outline-variant/30 text-on-surface'
        }`}
        style={{ printColorAdjust: 'exact', WebkitPrintColorAdjust: 'exact' }}
      >
        {/* Modern Bold Top Geometric Bar */}
        <div className="absolute top-0 left-0 right-0 h-2 bg-primary" />

        <div className="flex items-start justify-between gap-4 z-10">
          <div>
            <div className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-md bg-primary-container text-on-primary text-[10px] font-bold uppercase tracking-wider mb-2">
              <span className="material-symbols-outlined text-[13px]">verified</span>
              <span>Accreditation Certificate</span>
            </div>
            <h2 className={`text-xl sm:text-2xl font-bold tracking-tight uppercase ${isLight ? 'text-white' : 'text-on-surface'}`}>
              Certificate of Participation
            </h2>
          </div>
          <div className={`w-10 h-10 rounded-lg flex items-center justify-center font-bold text-lg ${isLight ? 'bg-slate-800 text-sky-300' : 'bg-surface-container-low text-primary'}`}>
            E
          </div>
        </div>

        <div className={`flex-1 flex flex-col ${posJustify} py-2 z-10`}>
          <p className={`text-xs uppercase tracking-wider mb-1 font-semibold ${isLight ? 'text-slate-300' : 'text-outline'}`}>
            Awarded to
          </p>
          <div className={`text-2xl sm:text-3xl font-bold tracking-tight truncate mb-3 ${isLight ? 'text-sky-300' : 'text-primary'}`}>
            {volunteerName}
          </div>
          <p className={`text-sm max-w-lg leading-relaxed ${isLight ? 'text-slate-200' : 'text-on-surface-variant'}`}>
            In formal recognition of outstanding performance, active duty attendance, and technical logistics execution at{' '}
            <span className={`font-semibold ${isLight ? 'text-white' : 'text-on-surface'}`}>{eventName}</span>.
          </p>
        </div>

        <div className={`pt-4 border-t flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 z-10 ${isLight ? 'border-slate-700' : 'border-outline-variant/20'}`}>
          <div className={`flex items-center gap-6 text-xs font-label-md ${isLight ? 'text-slate-300' : 'text-outline'}`}>
            <div>
              <span className={`block text-[10px] uppercase ${isLight ? 'text-slate-400' : 'text-outline'}`}>Issue Date</span>
              <span className={`font-semibold ${isLight ? 'text-white' : 'text-on-surface'}`}>{date}</span>
            </div>
            <div className={`w-px h-6 ${isLight ? 'bg-slate-700' : 'bg-outline-variant/30'}`} />
            <div>
              <span className={`block text-[10px] uppercase ${isLight ? 'text-slate-400' : 'text-outline'}`}>Verified Hours</span>
              <span className={`font-semibold font-mono ${isLight ? 'text-white' : 'text-on-surface'}`}>{hours} hrs</span>
            </div>
          </div>

          <div className="flex flex-col items-start sm:items-end text-xs">
            <div className={`w-40 border-b mb-1 ${isLight ? 'border-slate-600' : 'border-outline-variant/60'}`} />
            <span className={`font-medium ${isLight ? 'text-white' : 'text-on-surface'}`}>{APP_NAME} Operations Director</span>
            <span className={`text-[10px] ${isLight ? 'text-slate-400' : 'text-outline'}`}>Verified Digital Credential</span>
          </div>
        </div>
      </div>
    )
  }

  // 2. MINIMAL TEMPLATE
  if (templateId === 'minimal') {
    return (
      <div
        className={`w-full aspect-[1.414/1] rounded-xl border shadow-sm p-6 sm:p-10 relative flex flex-col items-center text-center justify-between overflow-hidden ${
          isLight
            ? 'bg-slate-900 border-slate-700 text-white'
            : 'bg-surface-container-lowest border-outline-variant/30 text-on-surface'
        }`}
        style={{ printColorAdjust: 'exact', WebkitPrintColorAdjust: 'exact' }}
      >
        <div className="flex flex-col items-center gap-2">
          <span className={`text-[11px] font-mono uppercase tracking-widest ${isLight ? 'text-slate-400' : 'text-outline'}`}>
            Credential · Reference #EVT-CERT
          </span>
          <h2 className={`text-lg sm:text-xl font-medium tracking-wide uppercase ${isLight ? 'text-white' : 'text-on-surface'}`}>
            Certificate of Service
          </h2>
        </div>

        <div className={`flex-1 flex flex-col items-center ${posJustify} max-w-lg`}>
          <p className={`text-xs italic mb-3 ${isLight ? 'text-slate-300' : 'text-outline'}`}>Presented to</p>
          <div className={`text-2xl sm:text-3xl font-serif font-semibold tracking-normal mb-4 ${isLight ? 'text-white' : 'text-on-surface'}`}>
            {volunteerName}
          </div>
          <p className={`text-xs sm:text-sm leading-relaxed ${isLight ? 'text-slate-200' : 'text-on-surface-variant'}`}>
            For operational participation and voluntary contributions during{' '}
            <span className={`font-medium ${isLight ? 'text-white' : 'text-on-surface'}`}>{eventName}</span>.
          </p>
        </div>

        <div className={`w-full max-w-md pt-4 border-t flex items-center justify-between text-xs font-mono ${isLight ? 'border-slate-700 text-slate-300' : 'border-outline-variant/30 text-outline'}`}>
          <div>
            <span>DATE: </span>
            <span className={`font-semibold ${isLight ? 'text-white' : 'text-on-surface'}`}>{date}</span>
          </div>
          <div>
            <span>HOURS: </span>
            <span className={`font-semibold ${isLight ? 'text-white' : 'text-on-surface'}`}>{hours}</span>
          </div>
          <div>
            <span>STATUS: </span>
            <span className={`font-semibold ${isLight ? 'text-sky-300' : 'text-primary'}`}>VERIFIED</span>
          </div>
        </div>
      </div>
    )
  }

  // 3. CLASSIC TEMPLATE (Default)
  return (
    <div
      className={`w-full aspect-[1.414/1] rounded-xl border-2 shadow-sm p-6 sm:p-8 relative flex flex-col items-center text-center justify-between overflow-hidden ${
        isLight
          ? 'bg-slate-900 border-slate-600 text-white'
          : 'bg-surface-container-lowest border-primary/20 text-on-surface'
      }`}
      style={{ printColorAdjust: 'exact', WebkitPrintColorAdjust: 'exact' }}
    >
      {/* Decorative Inner Line */}
      <div className={`absolute inset-2 border rounded-lg pointer-events-none ${isLight ? 'border-slate-700' : 'border-primary/10'}`} />

      <div className="flex flex-col items-center relative z-10">
        {/* Top EvenTra Badge */}
        <div className={`inline-flex items-center gap-1.5 px-3 py-1 rounded-full border mb-2 ${isLight ? 'bg-slate-800 text-sky-300 border-slate-600' : 'bg-primary/10 text-primary border-primary/20'}`}>
          <span className="material-symbols-outlined text-[14px]">layers</span>
          <span className="font-label-sm text-label-sm uppercase font-bold tracking-wider">
            {APP_NAME} Verified Credential
          </span>
        </div>

        <h2 className={`font-headline-lg text-headline-lg font-bold uppercase tracking-tight mb-1 ${isLight ? 'text-white' : 'text-on-surface'}`}>
          Certificate of Participation
        </h2>
        <p className={`font-body-sm text-body-sm uppercase tracking-widest ${isLight ? 'text-slate-300' : 'text-outline'}`}>
          This certificate is proudly presented to
        </p>
      </div>

      {/* Volunteer Name */}
      <div className={`flex-1 flex flex-col items-center ${posJustify} relative z-10`}>
        <div className="py-1 px-4 mb-2">
          <span className={`font-headline-xl text-headline-xl italic font-semibold font-serif ${isLight ? 'text-sky-300' : 'text-primary'}`}>
            {volunteerName}
          </span>
          <div className={`w-48 h-0.5 mx-auto mt-1.5 ${isLight ? 'bg-sky-400/50' : 'bg-primary/30'}`} />
        </div>

        <p className={`font-body-md text-body-md max-w-md mb-0.5 ${isLight ? 'text-slate-200' : 'text-on-surface-variant'}`}>
          For dedicated service and contributions to
        </p>
        <p className={`font-headline-sm text-headline-sm font-semibold ${isLight ? 'text-white' : 'text-on-surface'}`}>
          {eventName}
        </p>
      </div>

      <div className="w-full max-w-md flex flex-col items-center gap-3 relative z-10">
        {/* Metadata Row */}
        <div className={`grid grid-cols-2 gap-space-lg w-full py-2 px-4 rounded-lg border text-body-sm ${isLight ? 'bg-slate-800 border-slate-700' : 'bg-surface-container-low border-outline-variant/30'}`}>
          <div className="text-center">
            <span className={`block uppercase font-label-sm text-label-sm mb-0.5 ${isLight ? 'text-slate-400' : 'text-outline'}`}>Date</span>
            <span className={`font-semibold ${isLight ? 'text-white' : 'text-on-surface'}`}>{date}</span>
          </div>
          <div className={`text-center border-l ${isLight ? 'border-slate-700' : 'border-outline-variant/30'}`}>
            <span className={`block uppercase font-label-sm text-label-sm mb-0.5 ${isLight ? 'text-slate-400' : 'text-outline'}`}>Hours verified</span>
            <span className={`font-semibold font-mono ${isLight ? 'text-white' : 'text-on-surface'}`}>{hours} hrs</span>
          </div>
        </div>

        {/* Signature Line */}
        <div className="w-full flex flex-col items-center">
          <div className={`w-56 border-b mb-1 ${isLight ? 'border-slate-600' : 'border-outline-variant'}`} />
          <span className={`font-label-sm text-label-sm font-medium ${isLight ? 'text-white' : 'text-on-surface'}`}>
            Organiser Signature / {APP_NAME} Verification
          </span>
          <span className={`font-body-sm text-body-sm mt-0.5 ${isLight ? 'text-slate-400' : 'text-outline'}`}>Official Accreditation</span>
        </div>
      </div>
    </div>
  )
}
