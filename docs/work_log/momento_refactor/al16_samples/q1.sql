.timer on
select 'media', count(*) from media;
select 'media_access', count(*) from media_access;
select 'media_access deleted', count(*) from media_access where deleted_at is not null;
select 'retry_requests', count(*) from file_operation_retry_requests;
select 'llm_result_receipts', count(*) from llm_result_receipts;
select 'file_operation_groups', count(*) from file_operation_groups;
select 'fog', state, detail_level, count(*) from file_operation_groups group by 2,3;
select 'file_operation_entries', count(*) from file_operation_entries;
