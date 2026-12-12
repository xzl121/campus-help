USE campus_help;

-- Apply once to an existing ticket table.
CREATE INDEX idx_ticket_student_created_id
    ON ticket (student_id, created_at, id);
