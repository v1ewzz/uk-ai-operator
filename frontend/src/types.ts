// Канонические типы заявок (см. backend common/CanonicalRequest)

export type Source = 'max' | 'phone' | 'web_form' | 'email';
export type Status = 'new' | 'in_progress' | 'waiting' | 'done' | 'rejected';

export interface Resident {
  name: string | null;
  phone: string | null;
  contact: string | null;
}

export interface Property {
  address: string | null;
  apartment: string | null;
}

export interface RequestResponse {
  external_request_id: string;
  display_number: number;
  source: Source;
  status: Status;
  priority: string;
  category: string | null;
  description: string | null;
  resident: Resident;
  property: Property;
  transcript: string | null;
  metadata: Record<string, unknown> | null;
  assignee: string | null;
  created_at: string;
  updated_at: string;
}

export interface StatusHistoryRow {
  request_id: string;
  status: Status;
  comment: string | null;
  actor: string | null;
  created_at: string;
}

export interface Paged<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

export interface RoutingFieldRule {
  from: string;
  to: string;
  required: boolean;
}

export interface RoutingRule {
  id: number;
  source: Source;
  destination: 'database' | 'excel' | 'crm';
  enabled: boolean;
  field_mapping: string | null;
  updated_at: string;
}

export interface DeliveryRow {
  id: number;
  request_id: string;
  request_seq: number;
  request_source: string | null;
  request_address: string | null;
  destination: string;
  status: 'pending' | 'success' | 'error';
  error_text: string | null;
  attempts: number;
  created_at: string;
  last_attempt_at: string | null;
  updated_at: string;
}

export interface DeliverySummary {
  all: number;
  success: number;
  error: number;
  pending: number;
}

export interface StatsOverview {
  total: number;
  by_source: { source: string; label: string; count: number; delta_percent: number }[];
  by_status: { status: string; label: string; count: number }[];
  channels: {
    source: string;
    label: string;
    enabled: boolean;
    destination: string;
    status_text: string;
  }[];
  max_mode: string;
  llm_provider: string;
  speech_provider: string;
}
