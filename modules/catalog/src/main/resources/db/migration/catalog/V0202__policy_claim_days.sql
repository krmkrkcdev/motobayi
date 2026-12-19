-- Garanti başvurusu, iş emri tamamlandıktan sonra en geç kaç gün içinde gönderilmeli (distribütör belirler).
alter table distributor_policy
    add column claim_submission_days int not null default 30
        check (claim_submission_days between 1 and 365);
