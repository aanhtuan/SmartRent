export type CaseAppointment = {
  id: string;
  author_id: string;
  starts_at: string;
  ends_at: string;
  note: string;
  state: 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'REPLACED';
};

export type CaseThread = {
  revision: number;
  messages: { id: string; author_id: string; body: string; created_at: string }[];
  appointments: CaseAppointment[];
};
