SELECT m.name, f.id, f.seq, f."from", f."table", f."to", f.on_delete
FROM sqlite_master m, pragma_foreign_key_list(m.name) f WHERE m.type='table' ORDER BY f."table", m.name;
