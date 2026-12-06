# Lote de fecho dos refinamentos (Fases 0–4)

Todos os refinamentos `[ ]` das Fases 0–4 de [roadmap.md](roadmap.md), por ordem de trabalho, antes da
Fase 5. Um lote = um PR contra `main`. A fonte de verdade de cada item continua a ser o roadmap
(marca-se lá); aqui só se ordena e se agrupa. Prioridade primeiro, depois dependências.

Itens já feitos em parte (R4.9, R2.35 e outros) voltam aqui só pelo que falta.

| Lote | Tema | Itens | Prioridade |
|------|------|-------|------------|
| 1 | Defesa estável | R3.2, R3.4, R3.7, R3.16 | P1 |
| 2 | Clérigo | R3.17, R3.18, R3.19, R3.21, R3.22 (R3.20 é decisão, só documentar) | P1 |
| 3 | Guardas visíveis e equipados | R3.26, R3.27, R3.29, R3.30, R3.32 | P1/P2 |
| 4 | Reparação e raids | R3.12, R3.5, R3.6, R3.11, R3.13 | P1/P2 |
| 5 | Cartógrafo e culturas | R1.11, R2.22, R1.8, R1.9 | P1/P2 |
| 6 | Mercado e tesouraria | R4.7, R4.8, R4.9 (resto), R4.10, R4.13, R4.11, R4.12 | P2/P3 |
| 7 | Contratos | R1.23, R1.24, R1.25, R1.39 | P2/P3 |
| 8 | Construção | R2.3, R2.4, R2.7, R2.8, R2.12, R2.15, R2.13, R2.14 | P2/P3 |
| 9 | Colónias | R2.27, R2.34, R2.36 | P2 |
| 10 | Defesa P2/P3 | R3.3, R3.8, R3.9, R3.14, R3.15, R3.33 | P2/P3 |
| 11 | Economia e operação da vila | R1.2, R1.4, R1.6, R1.13, R1.16 | P2 |
| 12 | Fundações e operação | R0.5, R0.6, R0.7, R0.10, R0.12, R0.14, R0.15, R0.16, R0.17 | P2/P3 |

## Regras de trabalho

- Cada lote termina com build completo (`./gradlew build`, ambos os loaders) e PR com o que ficou por fazer.
- Item que precisa de desenho novo e não cabe no lote fica marcado "em parte" no roadmap, com o motivo.
- Dependências: R2.22 usa a R1.11 (cana → papel); R3.13 liga à reputação (R4.9); R1.24 liga ao R4.7.

## Estado

- [x] Lote 1 (R3.16 em parte: visão escalonada por fazer)  - [x] Lote 2 (R3.18/R3.19/R3.21 em parte)  - [x] Lote 3 (R3.26/R3.27/R3.29 em parte)  - [ ] Lote 4  - [ ] Lote 5  - [ ] Lote 6
- [ ] Lote 7  - [ ] Lote 8  - [ ] Lote 9  - [ ] Lote 10  - [ ] Lote 11  - [ ] Lote 12
