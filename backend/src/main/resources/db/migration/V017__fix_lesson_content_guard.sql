CREATE
OR REPLACE FUNCTION guard_lesson_has_content() RETURNS trigger LANGUAGE plpgsql AS '
DECLARE
  affected_lesson_ids uuid[] := ''{}''::uuid[];
  lid uuid;
BEGIN
  IF TG_TABLE_NAME = ''course_lesson'' THEN
    IF TG_OP = ''INSERT'' THEN
      affected_lesson_ids := ARRAY[NEW.id];
    ELSIF TG_OP = ''UPDATE'' THEN
      affected_lesson_ids := ARRAY[OLD.id, NEW.id];
    ELSE
      affected_lesson_ids := ARRAY[OLD.id];
    END IF;
  ELSE
    IF TG_OP = ''INSERT'' THEN
      affected_lesson_ids := ARRAY[NEW.lesson_id];
    ELSIF TG_OP = ''UPDATE'' THEN
      affected_lesson_ids := ARRAY[OLD.lesson_id, NEW.lesson_id];
    ELSE
      affected_lesson_ids := ARRAY[OLD.lesson_id];
    END IF;
  END IF;

  FOREACH lid IN ARRAY affected_lesson_ids LOOP
    IF lid IS NOT NULL
       AND EXISTS (SELECT 1 FROM course_lesson WHERE id = lid)
       AND NOT (
         EXISTS (SELECT 1 FROM course_lesson_resource WHERE lesson_id = lid)
         OR EXISTS (SELECT 1 FROM lesson_quiz WHERE lesson_id = lid)
         OR EXISTS (SELECT 1 FROM assignment WHERE lesson_id = lid)
       )
    THEN
      RAISE EXCEPTION
        ''A lesson must contain at least one resource, quiz, or assignment'';
    END IF;
  END LOOP;

  RETURN NULL;
END;
';