-- Reis da Cacheta: focused SQL checks for meld and hand partition rules.
-- Run after backend/supabase/schema.sql has been applied to a disposable Supabase project.
do $$
begin
  if not public.cacheta_is_meld('[{"id":1,"rank":5,"suit":1},{"id":2,"rank":5,"suit":2},{"id":3,"rank":5,"suit":3}]'::jsonb) then
    raise exception 'test_failed: three-card set';
  end if;
  if not public.cacheta_is_meld('[{"id":4,"rank":6,"suit":1},{"id":5,"rank":8,"suit":1},{"id":6,"rank":0,"suit":0,"joker":true}]'::jsonb) then
    raise exception 'test_failed: joker fills sequence gap';
  end if;
  if public.cacheta_is_meld('[{"id":7,"rank":6,"suit":1},{"id":8,"rank":6,"suit":1},{"id":9,"rank":6,"suit":2}]'::jsonb) then
    raise exception 'test_failed: duplicate suit in set must be rejected';
  end if;
  if not public.cacheta_is_valid_hand('[
    {"id":10,"rank":5,"suit":1},{"id":11,"rank":5,"suit":2},{"id":12,"rank":5,"suit":3},
    {"id":13,"rank":6,"suit":1},{"id":14,"rank":7,"suit":1},{"id":15,"rank":8,"suit":1},
    {"id":16,"rank":9,"suit":2},{"id":17,"rank":10,"suit":2},{"id":18,"rank":11,"suit":2}
  ]'::jsonb) then
    raise exception 'test_failed: valid nine-card partition';
  end if;
  if public.cacheta_is_valid_hand('[
    {"id":19,"rank":5,"suit":1},{"id":20,"rank":5,"suit":1},{"id":21,"rank":5,"suit":3}
  ]'::jsonb) then
    raise exception 'test_failed: invalid hand with duplicate card identity/suit';
  end if;
end $$;
