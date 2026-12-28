import { useLanguage } from '../../i18n/languageContext'
import { BulbIcon, CircleCheckIcon, CpuIcon, FlameIcon } from './icons'
import { MOMENTUM_REASONS } from './landingData'
import { Reveal } from './Reveal'

const ICONS = { cpu: CpuIcon, check: CircleCheckIcon, flame: FlameIcon, bulb: BulbIcon } as const

/** "Press Run. See the answer.": a big "0 ms" on the left and four reasons to keep going on the right. */
export function Momentum() {
  const { t } = useLanguage()

  return (
    <section aria-label={t('Built for momentum')} className="pb-[clamp(80px,11vw,150px)]">
      <div className="mx-auto grid w-full max-w-[1400px] items-start gap-[clamp(40px,7vw,120px)] px-[max(3vw,16px)] min-[901px]:grid-cols-2">
        <Reveal>
          <p className="mb-3 text-[17px] font-semibold text-primary">{t('Built for momentum')}</p>
          <h2 className="text-[clamp(34px,5vw,56px)] font-semibold leading-[1.05] tracking-[-0.04em]">
            {t('Press Run. See the answer.')}
          </h2>
          <p className="mt-10 text-[clamp(72px,11vw,148px)] font-bold leading-[0.9] tracking-[-0.05em]">
            0 ms
            <small className="mt-4 block text-[17px] font-normal leading-[1.5] tracking-normal text-muted">
              {t('to wait when you press Run. Your code runs in the browser, so feedback arrives as fast as you can type.')}
            </small>
          </p>
        </Reveal>

        <ul>
          {MOMENTUM_REASONS.map((reason, index) => {
            const Icon = ICONS[reason.icon]
            return (
              <Reveal
                as="li"
                key={reason.title}
                delay={index}
                className={`grid grid-cols-[auto_1fr] gap-[18px] border-t border-line py-[26px] ${
                  index === MOMENTUM_REASONS.length - 1 ? 'border-b' : ''
                }`}
              >
                <span className="grid size-11 place-items-center rounded-lg bg-base-content/[0.07]">
                  <Icon className="size-5" />
                </span>
                <div>
                  <h3 className="text-[19px] font-semibold tracking-[-0.015em]">{t(reason.title)}</h3>
                  <p className="mt-1 text-base text-muted">{t(reason.text)}</p>
                </div>
              </Reveal>
            )
          })}
        </ul>
      </div>
    </section>
  )
}
