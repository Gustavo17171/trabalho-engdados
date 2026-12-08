-- No pgAdmin, execute no banco postgres antes e depois da carga.
SELECT current_database() AS banco, current_user AS usuario,
       (SELECT ssl FROM pg_stat_ssl WHERE pid = pg_backend_pid()) AS ssl;

SELECT 'dim_departamento' AS tabela, COUNT(*) AS quantidade, 73 AS esperado FROM dw.dim_departamento
UNION ALL SELECT 'dim_semestre', COUNT(*), 12 FROM dw.dim_semestre
UNION ALL SELECT 'dim_professor', COUNT(*), 1803 FROM dw.dim_professor
UNION ALL SELECT 'dim_disciplina', COUNT(*), 13002 FROM dw.dim_disciplina
UNION ALL SELECT 'fato_turma', COUNT(*), 22095 FROM dw.fato_turma;

-- Deve retornar 0.
SELECT COUNT(*) AS fatos_sem_dimensao
FROM dw.fato_turma f
LEFT JOIN dw.dim_departamento dep USING (sk_departamento)
LEFT JOIN dw.dim_semestre sem USING (sk_semestre)
LEFT JOIN dw.dim_professor pro USING (sk_professor)
LEFT JOIN dw.dim_disciplina dis USING (sk_disciplina)
WHERE dep.sk_departamento IS NULL OR sem.sk_semestre IS NULL
   OR pro.sk_professor IS NULL OR dis.sk_disciplina IS NULL;
