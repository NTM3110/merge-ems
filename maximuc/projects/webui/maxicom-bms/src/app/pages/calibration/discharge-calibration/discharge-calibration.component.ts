import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute } from '@angular/router';
import { BaseChartDirective } from 'ng2-charts';
import { ChartConfiguration, Chart, registerables } from 'chart.js';
import { finalize } from 'rxjs/operators';

import { BatteryString } from '../../../interfaces/string.interface';
import { BatteryStringService } from '../../../services/battery-string.service';
import {
  DischargeCalibrationService,
  DischargeCalibrationConfig,
  DischargeEvent,
  DischargeSample,
  SocVoltageCurvePoint,
} from '../../../services/discharge-calibration.service';

@Component({
  selector: 'app-discharge-calibration',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatButtonModule,
    MatCardModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
    MatSelectModule,
    MatSnackBarModule,
    MatTableModule,
    BaseChartDirective,
  ],
  templateUrl: './discharge-calibration.component.html',
  styleUrl: './discharge-calibration.component.scss',
})
export class DischargeCalibrationComponent implements OnInit, OnDestroy {
  strings: BatteryString[] = [];
  selectedStringId = '';
  selectedString?: BatteryString;
  selectedStrName = '';
  events: DischargeEvent[] = [];
  filteredEvents: DischargeEvent[] = [];
  selectedEvent?: DischargeEvent;
  samples: DischargeSample[] = [];
  curve: SocVoltageCurvePoint[] = [];
  isLoading = false;
  startTime = this.toLocalInput(new Date());
  dischargeCurrent = 0;
  automaticMode = true;
  config: DischargeCalibrationConfig = {
    id: 1,
    dischargeCurrentDirection: 'NEGATIVE',
    automaticStartCurrentA: 6,
    automaticStopCurrentA: 0,
    sampleIntervalSeconds: 60,
    timeScaleFactor: 1,
    updatedAt: null,
  };
  refreshTimer: any;

  eventColumns = ['status', 'type', 'startTime', 'endTime', 'usedAh', 'soh', 'actions'];
  curveColumns = ['sourceEventId', 'active', 'points', 'createdAt', 'actions'];

  sampleChartData: ChartConfiguration['data'] = { labels: [], datasets: [] };
  curveChartData: ChartConfiguration['data'] = { labels: [], datasets: [] };
  chartOptions: ChartConfiguration['options'] = {
    responsive: true,
    maintainAspectRatio: false,
  };

  constructor(
    private route: ActivatedRoute,
    private stringService: BatteryStringService,
    private calibrationService: DischargeCalibrationService,
    private snackBar: MatSnackBar,
  ) {
    Chart.register(...registerables);
  }

  ngOnInit(): void {
    this.loadConfig();
    this.loadStrings();
    this.refreshTimer = setInterval(() => this.refresh(), 30000);
  }

  ngOnDestroy(): void {
    if (this.refreshTimer) {
      clearInterval(this.refreshTimer);
    }
  }

  loadStrings(): void {
    this.isLoading = true;
    this.stringService.getStrings().pipe(finalize(() => this.isLoading = false)).subscribe({
      next: strings => {
        this.strings = strings;
        if (strings.length > 0) {
          const requestedStringId = this.route.snapshot.queryParamMap.get('stringId');
          this.selectedStringId = requestedStringId && strings.some(s => s.id === requestedStringId)
            ? requestedStringId
            : strings[0].id;
          this.onStringChange();
        }
      },
      error: error => this.showError(error),
    });
  }

  onStringChange(): void {
    this.selectedString = this.strings.find(s => s.id === this.selectedStringId);
    this.selectedStrName = this.selectedString ? `str${this.selectedString.stringIndex}` : '';
    this.dischargeCurrent = this.selectedString?.ratedCapacity || 0;
    this.refresh();
  }

  refresh(): void {
    if (!this.selectedStrName) {
      return;
    }
    this.calibrationService.getEvents().subscribe({
      next: events => {
        this.events = events;
        this.filteredEvents = events.filter(e => e.strId === this.selectedStrName);
        this.selectedEvent = this.filteredEvents[0];
        this.loadSamples();
        this.loadCurve();
      },
      error: error => this.showError(error),
    });
  }

  startEvent(): void {
    if (!this.selectedStrName) {
      return;
    }
    const start = new Date(this.startTime);
    this.calibrationService.createEvent(
      this.selectedStrName,
      start,
      Number(this.dischargeCurrent),
      this.automaticMode,
      this.config.automaticStartCurrentA,
    ).subscribe({
      next: () => {
        this.snackBar.open('Discharge event created', 'Close', { duration: 2500 });
        this.refresh();
      },
      error: error => this.showError(error),
    });
  }

  loadConfig(): void {
    this.calibrationService.getConfig().subscribe({
      next: config => this.config = config,
      error: error => this.showError(error),
    });
  }

  saveConfig(): void {
    const normalized: DischargeCalibrationConfig = {
      ...this.config,
      automaticStartCurrentA: Math.max(0, Number(this.config.automaticStartCurrentA) || 0),
      automaticStopCurrentA: Math.max(0, Number(this.config.automaticStopCurrentA) || 0),
      sampleIntervalSeconds: Math.max(1, Math.floor(Number(this.config.sampleIntervalSeconds) || 60)),
      timeScaleFactor: Math.max(0.000001, Number(this.config.timeScaleFactor) || 1),
    };
    this.calibrationService.saveConfig(normalized).subscribe({
      next: config => {
        this.config = config;
        this.snackBar.open('Discharge config saved', 'Close', { duration: 2500 });
      },
      error: error => this.showError(error),
    });
  }

  stopEvent(event: DischargeEvent): void {
    this.calibrationService.stopEvent(event.id).subscribe({
      next: () => {
        this.snackBar.open('Discharge event stopped', 'Close', { duration: 2500 });
        this.refresh();
      },
      error: error => this.showError(error),
    });
  }

  selectEvent(event: DischargeEvent): void {
    this.selectedEvent = event;
    this.loadSamples();
  }

  promote(sourceEventId: number): void {
    this.calibrationService.promoteCurve(this.selectedStrName, sourceEventId).subscribe({
      next: () => {
        this.snackBar.open('Curve promoted', 'Close', { duration: 2500 });
        this.loadCurve();
      },
      error: error => this.showError(error),
    });
  }

  canStop(event: DischargeEvent): boolean {
    return event.status === 'RUNNING';
  }

  getCurveVersions(): Array<{ sourceEventId: number; active: boolean; createdAt: string; points: number }> {
    const groups = new Map<number, { sourceEventId: number; active: boolean; createdAt: string; points: number }>();
    this.curve.forEach(point => {
      const group = groups.get(point.sourceEventId) || {
        sourceEventId: point.sourceEventId,
        active: false,
        createdAt: point.createdAt,
        points: 0,
      };
      group.active = group.active || point.active;
      group.points += 1;
      group.createdAt = point.createdAt || group.createdAt;
      groups.set(point.sourceEventId, group);
    });
    return Array.from(groups.values()).sort((a, b) => b.sourceEventId - a.sourceEventId);
  }

  private loadSamples(): void {
    if (!this.selectedEvent) {
      this.samples = [];
      this.updateSampleChart();
      return;
    }
    this.calibrationService.getSamples(this.selectedEvent.id).subscribe({
      next: samples => {
        this.samples = samples;
        this.updateSampleChart();
      },
      error: error => this.showError(error),
    });
  }

  private loadCurve(): void {
    this.calibrationService.getCurve(this.selectedStrName).subscribe({
      next: curve => {
        this.curve = curve;
        this.updateCurveChart();
      },
      error: error => this.showError(error),
    });
  }

  private updateSampleChart(): void {
    this.sampleChartData = {
      labels: this.samples.map(s => this.formatTime(s.sampleTime)),
      datasets: [
        {
          data: this.samples.map(s => s.avgVoltageV ?? 0),
          label: 'Average Voltage (V)',
          type: 'line',
          borderColor: '#1976d2',
          backgroundColor: 'rgba(25, 118, 210, 0.1)',
        },
        {
          data: this.samples.map(s => s.usedAh ?? 0),
          label: 'Used Ah',
          type: 'line',
          borderColor: '#2e7d32',
          backgroundColor: 'rgba(46, 125, 50, 0.1)',
        },
      ],
    };
  }

  private updateCurveChart(): void {
    const active = this.curve.filter(p => p.active).sort((a, b) => a.socPct - b.socPct);
    this.curveChartData = {
      labels: active.map(p => p.socPct.toFixed(0)),
      datasets: [
        {
          data: active.map(p => p.voltageV),
          label: 'Active Voltage Curve',
          type: 'line',
          borderColor: '#7b1fa2',
          backgroundColor: 'rgba(123, 31, 162, 0.1)',
        },
      ],
    };
  }

  private toLocalInput(date: Date): string {
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
  }

  formatDate(value?: string | null): string {
    return value ? new Date(value).toLocaleString() : '-';
  }

  formatTime(value?: string | null): string {
    return value ? new Date(value).toLocaleTimeString() : '-';
  }

  private showError(error: any): void {
    console.error(error);
    this.snackBar.open(error?.message || 'Request failed', 'Close', { duration: 3000 });
  }
}
