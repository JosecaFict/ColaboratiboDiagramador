/**
 * El identificador que trajo el archivo de Enterprise Architect (ADR-014,
 * rebanada f). Solo lectura: se fija al crear y el servidor rechaza editarlo,
 * porque es lo que permite reconocer el elemento al reimportar.
 */
export function IdExterno({ valor }: { valor?: string | null }) {
  if (!valor) return null
  return (
    <p className="tenue id-externo" title="Identificador del archivo de origen (solo lectura)">
      Id externo: <code>{valor}</code>
    </p>
  )
}
