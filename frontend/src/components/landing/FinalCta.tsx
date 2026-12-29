import { Link } from 'react-router-dom'
import { useLanguage } from '../../i18n/languageContext'
import { ArrowRightIcon } from './icons'
import { Reveal } from './Reveal'

/** The last call to action: a navy band (the same in both themes, as in the prototype) above the footer. */
export function FinalCta() {
  const { t } = useLanguage()

  return (
    <section
      aria-label={t('Get started')}
      className="border-y border-white/10 bg-[#111a2e] py-[clamp(80px,11vw,150px)] text-[#eef2f8]"
    >
      <Reveal className="mx-auto w-full max-w-[1400px] px-[max(3vw,16px)]">
        <h2 className="max-w-[16ch] text-[clamp(34px,5vw,56px)] font-semibold leading-[1.05] tracking-[-0.04em]">
          {t('Your first mission takes about four minutes.')}
        </h2>
        <div className="mt-8 flex flex-col gap-3 sm:flex-row">
          <Link to="/register" className="btn btn-primary h-11 min-h-11 rounded-[10px] px-[22px] text-[15px] font-semibold">
            {t('Create a free account')}
          </Link>
          <Link
            to="/problems"
            className="btn h-11 min-h-11 gap-2 rounded-[10px] border-0 bg-transparent px-[22px] text-[15px] font-semibold text-[#eef2f8] shadow-none hover:bg-white/10"
          >
            {t('See all missions')}
            <ArrowRightIcon className="size-4" />
          </Link>
        </div>
      </Reveal>
    </section>
  )
}
