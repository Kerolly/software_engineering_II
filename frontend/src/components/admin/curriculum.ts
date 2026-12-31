import { useQuery } from '@tanstack/react-query'
import { getAdminCurriculum } from '../../api/mock/adminApi'
import type { AdminLanguage, AdminSector, AdminStage } from '../../api/mock/adminTypes'
import { ADMIN_KEY } from './adminQueries'

/** A sector with its place: the sectors of a language are numbered in one row, across its stages. */
export interface PlacedSector extends AdminSector {
  /** "02", or null for an archived sector. */
  number: string | null
  stage: AdminStage
  stageNumber: number | null
  language: AdminLanguage
}

export function placeSectors(languages: AdminLanguage[]): PlacedSector[] {
  return languages.flatMap((language) => {
    let sectorNumber = 0
    let stageNumber = 0
    return language.stages.flatMap((stage) => {
      const isStageShown = stage.status !== 'ARCHIVED'
      if (isStageShown) stageNumber++
      const currentStage = isStageShown ? stageNumber : null
      return stage.sectors.map((sector) => ({
        ...sector,
        number: isStageShown && !sector.isArchived ? String(++sectorNumber).padStart(2, '0') : null,
        stage,
        stageNumber: currentStage,
        language,
      }))
    })
  })
}

export const useCurriculum = () => useQuery({ queryKey: [ADMIN_KEY, 'curriculum'], queryFn: getAdminCurriculum })

/** "02.04": the number of the sector and the position in it. */
export const placeCode = (sector: PlacedSector | undefined, position: number) =>
  `${sector?.number ?? '–'}.${String(position).padStart(2, '0')}`
