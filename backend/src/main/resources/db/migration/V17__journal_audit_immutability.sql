-- DB-04 (A3.1) : Immutabilité du journal d'audit (append-only).
CREATE OR REPLACE FUNCTION fn_proteger_journal_audit()
RETURNS TRIGGER AS $$
BEGIN
  RAISE EXCEPTION 'Le journal d''audit est immuable : opération % interdite.', TG_OP;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_proteger_journal_audit ON journal_audit;

CREATE TRIGGER trg_proteger_journal_audit
BEFORE UPDATE OR DELETE ON journal_audit
FOR EACH ROW
EXECUTE FUNCTION fn_proteger_journal_audit();
