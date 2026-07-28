import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map } from 'rxjs';

export type DischargeEventStatus = 'PENDING' | 'RUNNING' | 'STOPPED' | 'SUCCESS' | 'FAILED' | 'CHARGE_DETECTED';
export type DischargeEventType = 'BASELINE_CALIBRATION' | 'SOH_CHECK';

export interface DischargeEvent {
  id: number;
  strId: string;
  eventType: DischargeEventType;
  baselineEventId: number | null;
  current: number | null;
  usedAh: number | null;
  baselineUsedAh: number | null;
  computedSoh: number | null;
  vcutoffSocPct: number | null;
  endpointReached: boolean;
  startedFull: boolean;
  automaticMode: boolean;
  automaticStartCurrentA: number | null;
  sampleIntervalSeconds: number;
  timeScaleFactor: number;
  status: DischargeEventStatus;
  startTime: string;
  endTime: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface DischargeSample {
  id: number;
  eventId: number;
  strId: string;
  sampleTime: string;
  avgVoltageV: number | null;
  currentA: number | null;
  deltaSeconds: number | null;
  usedAh: number | null;
  temperatureC: number | null;
}

export interface SocVoltageCurvePoint {
  id: number;
  strId: string;
  sourceEventId: number;
  socPct: number;
  voltageV: number;
  sampleCount: number;
  active: boolean;
  createdAt: string;
}

export interface DischargeCalibrationConfig {
  id: number;
  dischargeCurrentDirection: 'NEGATIVE' | 'POSITIVE';
  automaticStartCurrentA: number;
  automaticStopCurrentA: number;
  sampleIntervalSeconds: number;
  timeScaleFactor: number;
  updatedAt: string | null;
}

interface ApiResponse<T> {
  success: boolean;
  description?: string;
  data: T;
}

@Injectable({ providedIn: 'root' })
export class DischargeCalibrationService {
  private readonly eventUrl = '/rest/discharge-event';
  private readonly curveUrl = '/rest/soc-voltage-curve';
  private readonly configUrl = '/rest/discharge-calibration-config';

  constructor(private http: HttpClient) {}

  getEvents(): Observable<DischargeEvent[]> {
    return this.http.get<ApiResponse<DischargeEvent[]>>(this.eventUrl).pipe(
      map(response => response.data || [])
    );
  }

  getConfig(): Observable<DischargeCalibrationConfig> {
    return this.http.get<ApiResponse<DischargeCalibrationConfig>>(this.configUrl).pipe(
      map(response => response.data)
    );
  }

  saveConfig(config: DischargeCalibrationConfig): Observable<DischargeCalibrationConfig> {
    const query = [
      `dischargeCurrentDirection=${encodeURIComponent(config.dischargeCurrentDirection)}`,
      `automaticStartCurrentA=${encodeURIComponent(String(config.automaticStartCurrentA))}`,
      `automaticStopCurrentA=${encodeURIComponent(String(config.automaticStopCurrentA))}`,
      `sampleIntervalSeconds=${encodeURIComponent(String(config.sampleIntervalSeconds))}`,
      `timeScaleFactor=${encodeURIComponent(String(config.timeScaleFactor))}`,
    ].join('&');
    return this.http.post<ApiResponse<DischargeCalibrationConfig>>(`${this.configUrl}?${query}`, null).pipe(
      map(response => response.data)
    );
  }

  createEvent(
    strId: string,
    startTime: Date,
    current: number,
    automaticMode = false,
    automaticStartCurrentA?: number | null
  ): Observable<DischargeEvent> {
    const query = [
      `strId=${encodeURIComponent(strId)}`,
      `startTime=${encodeURIComponent(startTime.toISOString())}`,
      `current=${encodeURIComponent(String(current))}`,
      `automaticMode=${encodeURIComponent(String(automaticMode))}`,
      automaticStartCurrentA === undefined || automaticStartCurrentA === null
        ? ''
        : `automaticStartCurrentA=${encodeURIComponent(String(automaticStartCurrentA))}`,
    ].filter(Boolean).join('&');
    return this.http.post<ApiResponse<DischargeEvent>>(`${this.eventUrl}/create?${query}`, null).pipe(
      map(response => response.data)
    );
  }

  stopEvent(id: number): Observable<void> {
    return this.http.post<ApiResponse<null>>(`${this.eventUrl}/stop?id=${encodeURIComponent(String(id))}`, null).pipe(
      map(() => undefined)
    );
  }

  getSamples(eventId: number): Observable<DischargeSample[]> {
    return this.http.get<ApiResponse<DischargeSample[]>>(`${this.eventUrl}/samples?id=${encodeURIComponent(String(eventId))}`).pipe(
      map(response => response.data || [])
    );
  }

  getCurve(strId: string): Observable<SocVoltageCurvePoint[]> {
    return this.http.get<ApiResponse<SocVoltageCurvePoint[]>>(`${this.curveUrl}?strId=${encodeURIComponent(strId)}`).pipe(
      map(response => response.data || [])
    );
  }

  promoteCurve(strId: string, sourceEventId: number): Observable<void> {
    const query = `strId=${encodeURIComponent(strId)}&sourceEventId=${encodeURIComponent(String(sourceEventId))}`;
    return this.http.post<ApiResponse<null>>(`${this.curveUrl}/promote?${query}`, null).pipe(
      map(() => undefined)
    );
  }
}
