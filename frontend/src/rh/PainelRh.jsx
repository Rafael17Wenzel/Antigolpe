import { useCallback, useEffect, useMemo, useState } from 'react';
import { AlertTriangle, Briefcase, CircleAlert, Flag, KeyRound, LoaderCircle, RefreshCw, Search } from 'lucide-react';

import { painelRh } from '../api';
import { data, dataHora } from './util';

const numero = (n) => n.toLocaleString('pt-BR');
const pct = (parte, total) => (total ? Math.round((parte / total) * 100) : 0);
const diaCurto = (iso) => {
  const [, m, d] = iso.split('-');
  return `${d}/${m}`;
};

/** Painel do RH: indicadores, gráficos e listas curtas (dados de GET /api/admin/painel). */
export default function PainelRh({ chamar, onIrPara }) {
  const [painel, setPainel] = useState(null);
  const [erro, setErro] = useState(null);

  const carregar = useCallback(
    () =>
      chamar(painelRh)
        .then((dados) => {
          setPainel(dados);
          setErro(null);
        })
        .catch((e) => {
          if (e.status !== 401) setErro(e.message);
        }),
    [chamar],
  );

  useEffect(() => {
    carregar();
  }, [carregar]);

  if (!painel) {
    return erro ? (
      <Erro mensagem={erro} />
    ) : (
      <p className="flex items-center gap-2 text-sm text-texto-suave">
        <LoaderCircle size={16} aria-hidden="true" className="animate-spin" /> Carregando painel…
      </p>
    );
  }

  const ind = painel.indicadores;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-lg font-bold text-texto">Visão geral</h3>
          <p className="text-xs text-texto-suave">Atualizado em {dataHora(painel.geradoEm)} · horário de Brasília</p>
        </div>
        <button
          type="button"
          onClick={carregar}
          className="inline-flex min-h-alvo items-center gap-1.5 rounded-lg border border-borda-forte px-3 text-xs font-semibold text-texto hover:bg-superficie-2"
        >
          <RefreshCw size={14} aria-hidden="true" /> Atualizar
        </button>
      </div>
      {erro && <Erro mensagem={erro} />}

      <ul className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-4" aria-label="Indicadores">
        <Indicador icone={Briefcase} rotulo="Vagas publicadas" valor={ind.vagasPublicadas} detalhe={`de ${numero(ind.vagasTotal)} cadastradas`} />
        <Indicador icone={KeyRound} rotulo="Tokens ativos" valor={ind.tokensAtivos} detalhe={`${numero(ind.tokensAVencer)} vencem em até 30 dias`} alerta={ind.tokensAVencer > 0} />
        <Indicador
          icone={Search}
          rotulo="Consultas (30 dias)"
          valor={ind.consultas30d}
          detalhe={`${pct(ind.consultasConfirmadas30d, ind.consultas30d)}% confirmadas no cadastro`}
        />
        <Indicador
          icone={Flag}
          rotulo="Denúncias (30 dias)"
          valor={ind.denuncias30d}
          detalhe={`${numero(ind.denunciasComPrejuizo30d)} com prejuízo informado`}
          alerta={ind.denunciasComPrejuizo30d > 0}
        />
      </ul>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-3">
        <Cartao titulo="Consultas por dia" subtitulo="Últimos 30 dias" className="xl:col-span-2">
          <ColunasEmpilhadas dias={painel.consultasPorDia} />
        </Cartao>
        <Cartao titulo="Vagas por situação" subtitulo="Todas as vagas">
          <BarrasHorizontais itens={painel.vagasPorSituacao} rotuloTabela="Situação" />
          <h5 className="mb-2 mt-5 text-xs font-bold uppercase tracking-wide text-texto">Por modalidade</h5>
          <BarrasHorizontais itens={painel.vagasPorModalidade} rotuloTabela="Modalidade" />
        </Cartao>
      </div>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-3">
        <Cartao titulo="Denúncias por semana" subtitulo="Últimas 8 semanas (segunda a domingo)" className="xl:col-span-2">
          <ColunasSemanais semanas={painel.denunciasPorSemana} />
        </Cartao>
        <Cartao titulo="Como as pessoas foram lesadas" subtitulo="Denúncias com prejuízo, por tipo">
          {painel.prejuizoPorTipo.every((p) => p.quantidade === 0) ? (
            <p className="text-sm text-texto-suave">Nenhuma denúncia com prejuízo informado.</p>
          ) : (
            <BarrasHorizontais itens={painel.prejuizoPorTipo} rotuloTabela="Tipo de prejuízo" />
          )}
        </Cartao>
      </div>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-3">
        <Cartao titulo="Vagas publicadas por UF" subtitulo="Remotas sem UF aparecem como “Remota”">
          {painel.vagasPublicadasPorUf.length === 0 ? (
            <p className="text-sm text-texto-suave">Nenhuma vaga publicada.</p>
          ) : (
            <BarrasHorizontais itens={painel.vagasPublicadasPorUf} rotuloTabela="UF" />
          )}
        </Cartao>

        <Cartao titulo="Tokens que vencem em até 30 dias" subtitulo="Vagas publicadas">
          {painel.tokensAVencer.length === 0 ? (
            <p className="text-sm text-texto-suave">Nenhum token perto de vencer.</p>
          ) : (
            <ul className="divide-y divide-borda text-sm">
              {painel.tokensAVencer.map((t) => (
                <li key={t.codigo} className="py-2">
                  <p className="font-semibold text-texto">{t.cargo}</p>
                  <p className="flex flex-wrap items-center justify-between gap-1 text-xs text-texto-suave">
                    <code className="font-mono text-texto">{t.codigo}</code>
                    <span>vence em {data(t.validoAte)}</span>
                  </p>
                </li>
              ))}
            </ul>
          )}
          <BotaoLink onClick={() => onIrPara('vagas')}>Gerenciar vagas</BotaoLink>
        </Cartao>

        <Cartao titulo="Últimas denúncias" subtitulo="As 5 mais recentes">
          {painel.ultimasDenuncias.length === 0 ? (
            <p className="text-sm text-texto-suave">Nenhuma denúncia registrada.</p>
          ) : (
            <ul className="divide-y divide-borda text-sm">
              {painel.ultimasDenuncias.map((d) => (
                <li key={d.protocolo} className="py-2">
                  <p className="flex flex-wrap items-center justify-between gap-1">
                    <span className="font-mono text-xs font-semibold text-texto">{d.protocolo}</span>
                    <span className="text-xs text-texto-suave">{dataHora(d.registradaEm)}</span>
                  </p>
                  <p className="text-xs">
                    {d.tipoPrejuizoRotulo ? (
                      <span className="inline-flex items-center gap-1 font-semibold text-perigo-texto">
                        <AlertTriangle size={12} aria-hidden="true" /> {d.tipoPrejuizoRotulo}
                      </span>
                    ) : (
                      <span className="text-texto-suave">Sem prejuízo informado</span>
                    )}
                  </p>
                </li>
              ))}
            </ul>
          )}
          <BotaoLink onClick={() => onIrPara('denuncias')}>Ver todas as denúncias</BotaoLink>
        </Cartao>
      </div>
    </div>
  );
}

// ---------------------------------------------------------------------------------------------

function Erro({ mensagem }) {
  return (
    <p role="alert" className="flex items-start gap-2 rounded-lg border border-perigo-borda bg-perigo-fundo p-3 text-sm text-perigo-texto">
      <CircleAlert size={16} aria-hidden="true" className="mt-0.5 shrink-0" />
      {mensagem}
    </p>
  );
}

function Indicador({ icone: Icone, rotulo, valor, detalhe, alerta }) {
  return (
    <li className="contorno-ac rounded-xl border border-borda bg-superficie-2 p-4">
      <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-texto-suave">
        <Icone size={15} aria-hidden="true" className="text-primaria" />
        {rotulo}
      </p>
      <p className="mt-2 text-3xl font-bold tabular-nums text-texto">{numero(valor)}</p>
      <p className={`mt-1 text-xs ${alerta ? 'font-semibold text-alerta-texto' : 'text-texto-suave'}`}>{detalhe}</p>
    </li>
  );
}

function Cartao({ titulo, subtitulo, className = '', children }) {
  return (
    <section className={`contorno-ac rounded-xl border border-borda bg-superficie p-4 ${className}`} aria-label={titulo}>
      <h4 className="text-sm font-bold text-texto">{titulo}</h4>
      {subtitulo && <p className="mb-3 text-xs text-texto-suave">{subtitulo}</p>}
      {children}
    </section>
  );
}

function BotaoLink({ onClick, children }) {
  return (
    <button type="button" onClick={onClick} className="mt-3 inline-flex min-h-[32px] items-center text-xs font-bold text-primaria hover:underline">
      {children} →
    </button>
  );
}

function TabelaDados({ legenda, colunas, linhas }) {
  return (
    <details className="mt-3 text-xs text-texto">
      <summary className="cursor-pointer font-semibold text-texto-suave">Ver dados em tabela</summary>
      <div className="mt-2 max-h-56 overflow-auto">
        <table className="w-full text-left">
          <caption className="sr-only">{legenda}</caption>
          <thead>
            <tr>
              {colunas.map((c) => (
                <th key={c} scope="col" className="border-b border-borda py-1 pr-3">
                  {c}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {linhas.map((l) => (
              <tr key={l[0]}>
                {l.map((v, i) => (
                  <td key={i} className="py-0.5 pr-3 tabular-nums">
                    {v}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  );
}

/** Magnitude em uma só cor; valor escrito ao lado (texto em tinta de texto, não na cor da série). */
function BarrasHorizontais({ itens, rotuloTabela }) {
  const max = Math.max(1, ...itens.map((i) => i.quantidade));
  return (
    <>
      <ul className="space-y-2">
        {itens.map((i) => (
          <li key={i.chave} className="text-xs">
            <div className="mb-0.5 flex justify-between gap-2 text-texto">
              <span>{i.rotulo}</span>
              <span className="font-semibold tabular-nums">{numero(i.quantidade)}</span>
            </div>
            <div className="h-2 rounded-full bg-superficie-2" aria-hidden="true">
              {i.quantidade > 0 && (
                <div className="h-2 rounded-full bg-serie-1" style={{ width: `${Math.max(2, (i.quantidade / max) * 100)}%` }} />
              )}
            </div>
          </li>
        ))}
      </ul>
      <TabelaDados legenda={rotuloTabela} colunas={[rotuloTabela, 'Quantidade']} linhas={itens.map((i) => [i.rotulo, numero(i.quantidade)])} />
    </>
  );
}

const ALTURA = 160;
const MARGEM = { topo: 8, base: 22, esquerda: 28 };

function escala(max) {
  const passo = max <= 4 ? 1 : Math.ceil(max / 4);
  const topo = Math.max(passo * 4, 1);
  return { topo, marcas: [0, 1, 2, 3, 4].map((k) => k * passo).filter((v) => v <= topo) };
}

function Legenda({ series }) {
  return (
    <ul className="mb-2 flex flex-wrap gap-4 text-xs text-texto" aria-label="Legenda">
      {series.map((s) => (
        <li key={s.nome} className="flex items-center gap-1.5">
          <span className={`inline-block h-2.5 w-2.5 rounded-sm ${s.classe}`} aria-hidden="true" />
          {s.nome}
        </li>
      ))}
    </ul>
  );
}

function Eixos({ largura, marcas, topo }) {
  const y = (v) => MARGEM.topo + (ALTURA - MARGEM.topo - MARGEM.base) * (1 - v / topo);
  return marcas.map((m) => (
    <g key={m}>
      <line x1={MARGEM.esquerda} x2={largura} y1={y(m)} y2={y(m)} className="stroke-borda/40" strokeWidth="1" />
      <text x={MARGEM.esquerda - 6} y={y(m) + 3} textAnchor="end" className="fill-texto-suave text-[10px]">
        {m}
      </text>
    </g>
  ));
}

/** Consultas confirmadas x não confirmadas por dia (colunas empilhadas, 2 séries, com legenda e tooltip). */
function ColunasEmpilhadas({ dias }) {
  const [foco, setFoco] = useState(null);
  const largura = 600;
  const max = Math.max(...dias.map((d) => d.confirmadas + d.naoConfirmadas));
  const { topo, marcas } = escala(max);
  const util = largura - MARGEM.esquerda;
  const passoX = util / dias.length;
  const barra = Math.max(4, passoX - 4);
  const h = (v) => ((ALTURA - MARGEM.topo - MARGEM.base) * v) / topo;
  const base = ALTURA - MARGEM.base;
  const total = useMemo(() => dias.reduce((s, d) => s + d.confirmadas + d.naoConfirmadas, 0), [dias]);

  if (total === 0) return <p className="text-sm text-texto-suave">Nenhuma consulta nos últimos 30 dias.</p>;

  const atual = foco === null ? null : dias[foco];
  return (
    <div>
      <Legenda
        series={[
          { nome: 'Confirmadas', classe: 'bg-serie-1' },
          { nome: 'Não confirmadas', classe: 'bg-serie-2' },
        ]}
      />
      <div className="relative">
        <svg viewBox={`0 0 ${largura} ${ALTURA}`} className="h-auto w-full" role="img" aria-label={`Consultas por dia nos últimos 30 dias: ${total} no total`}>
          <Eixos largura={largura} marcas={marcas} topo={topo} />
          {dias.map((d, i) => {
            const x = MARGEM.esquerda + i * passoX + (passoX - barra) / 2;
            const hc = h(d.confirmadas);
            const hn = h(d.naoConfirmadas);
            return (
              <g key={d.data} onMouseEnter={() => setFoco(i)} onMouseLeave={() => setFoco(null)}>
                <rect x={MARGEM.esquerda + i * passoX} y={MARGEM.topo} width={passoX} height={base - MARGEM.topo} fill="transparent" />
                {hc > 0 && <rect x={x} y={base - hc} width={barra} height={hc} rx="2" className="fill-serie-1" />}
                {hn > 0 && <rect x={x} y={base - hc - hn - (hc > 0 ? 2 : 0)} width={barra} height={hn} rx="2" className="fill-serie-2" />}
                {i % 7 === 0 && (
                  <text x={x + barra / 2} y={ALTURA - 6} textAnchor="middle" className="fill-texto-suave text-[10px]">
                    {diaCurto(d.data)}
                  </text>
                )}
              </g>
            );
          })}
        </svg>
        {atual && (
          <div className="pointer-events-none absolute right-2 top-0 rounded-lg border border-borda bg-superficie px-3 py-2 text-xs text-texto shadow-md">
            <p className="font-semibold">{diaCurto(atual.data)}</p>
            <p>Confirmadas: {atual.confirmadas}</p>
            <p>Não confirmadas: {atual.naoConfirmadas}</p>
          </div>
        )}
      </div>
      <TabelaDados
        legenda="Consultas por dia"
        colunas={['Dia', 'Confirmadas', 'Não confirmadas']}
        linhas={dias.map((d) => [diaCurto(d.data), d.confirmadas, d.naoConfirmadas])}
      />
    </div>
  );
}

/** Denúncias por semana (uma série), com quantas tiveram prejuízo no tooltip e na tabela. */
function ColunasSemanais({ semanas }) {
  const [foco, setFoco] = useState(null);
  const largura = 600;
  const max = Math.max(...semanas.map((s) => s.total));
  const { topo, marcas } = escala(max);
  const util = largura - MARGEM.esquerda;
  const passoX = util / semanas.length;
  const barra = Math.min(40, passoX - 12);
  const h = (v) => ((ALTURA - MARGEM.topo - MARGEM.base) * v) / topo;
  const base = ALTURA - MARGEM.base;

  if (max === 0) return <p className="text-sm text-texto-suave">Nenhuma denúncia nas últimas 8 semanas.</p>;

  const atual = foco === null ? null : semanas[foco];
  return (
    <div>
      <div className="relative">
        <svg viewBox={`0 0 ${largura} ${ALTURA}`} className="h-auto w-full" role="img" aria-label="Denúncias por semana nas últimas 8 semanas">
          <Eixos largura={largura} marcas={marcas} topo={topo} />
          {semanas.map((s, i) => {
            const x = MARGEM.esquerda + i * passoX + (passoX - barra) / 2;
            const ht = h(s.total);
            return (
              <g key={s.inicio} onMouseEnter={() => setFoco(i)} onMouseLeave={() => setFoco(null)}>
                <rect x={MARGEM.esquerda + i * passoX} y={MARGEM.topo} width={passoX} height={base - MARGEM.topo} fill="transparent" />
                {ht > 0 && <rect x={x} y={base - ht} width={barra} height={ht} rx="3" className="fill-serie-1" />}
                {s.total > 0 && (
                  <text x={x + barra / 2} y={base - ht - 4} textAnchor="middle" className="fill-texto text-[10px] font-semibold">
                    {s.total}
                  </text>
                )}
                <text x={x + barra / 2} y={ALTURA - 6} textAnchor="middle" className="fill-texto-suave text-[10px]">
                  {diaCurto(s.inicio)}
                </text>
              </g>
            );
          })}
        </svg>
        {atual && (
          <div className="pointer-events-none absolute right-2 top-0 rounded-lg border border-borda bg-superficie px-3 py-2 text-xs text-texto shadow-md">
            <p className="font-semibold">Semana de {diaCurto(atual.inicio)}</p>
            <p>Denúncias: {atual.total}</p>
            <p>Com prejuízo: {atual.comPrejuizo}</p>
          </div>
        )}
      </div>
      <TabelaDados
        legenda="Denúncias por semana"
        colunas={['Semana de', 'Denúncias', 'Com prejuízo']}
        linhas={semanas.map((s) => [diaCurto(s.inicio), s.total, s.comPrejuizo])}
      />
    </div>
  );
}
