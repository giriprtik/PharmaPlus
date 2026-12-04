import type { components } from '../api/schema'

type Schemas = components['schemas']

export type BsDate = Schemas['BsDate']
export type TodayView = Schemas['TodayView']
export type Readiness = Schemas['Readiness']
export type ReadinessFinding = Schemas['ReadinessFinding']
export type CalendarStatus = NonNullable<TodayView['status']>
export type ReadinessIssue = NonNullable<ReadinessFinding['issue']>