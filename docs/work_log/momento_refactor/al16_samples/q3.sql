SELECT m.name AS child, f."from", f."table" AS parent, f."to", f.on_delete,
  (SELECT group_concat(il.name) FROM pragma_index_list(m.name) il WHERE (SELECT name FROM pragma_index_info(il.name) WHERE seqno=0) = f."from") AS leading_idx
FROM sqlite_master m, pragma_foreign_key_list(m.name) f
WHERE m.type='table' AND f."table" IN ('file_operation_groups','media','media_access','llm_result_receipts','file_operation_entries')
ORDER BY parent, child;
SELECT name, tbl_name FROM sqlite_master WHERE type='trigger' AND (sql LIKE '%DELETE ON media%' OR sql LIKE '%ON file_operation%' OR sql LIKE '%ON media_access%' OR sql LIKE '%ON llm_result_receipts%');
