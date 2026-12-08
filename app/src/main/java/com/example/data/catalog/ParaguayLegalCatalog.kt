package com.example.data.catalog

enum class SourceHierarchyLevel(val levelNumber: Int, val label: String) {
    NIVEL_1_GACETA_OFICIAL(1, "Nivel 1 · Publicación Oficial"),
    NIVEL_2_COMPILACIONES(2, "Nivel 2 · Compilaciones Oficiales"),
    NIVEL_3_ORGANO_EMISOR(3, "Nivel 3 · Órgano Emisor"),
    NIVEL_4_DATOS_ABIERTOS(4, "Nivel 4 · Datos Abiertos y Trámite"),
    NIVEL_5_FUENTES_PRIVADAS(5, "Nivel 5 · Repositorios Auxiliares")
}

enum class SourceVerificationStatus(val label: String) {
    ENLACE_OFICIAL_LISTADO("Por verificar en vivo"),
    DOCUMENTADO_NO_PROBADO("API documentada · No probada"),
    REPOSITORIO_AUXILIAR("Auxiliar · No oficial")
}

data class OfficialLegalPortal(
    val id: String,
    val title: String,
    val institution: String,
    val category: String,
    val url: String,
    val description: String,
    val hierarchyLevel: SourceHierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
    val verificationStatus: SourceVerificationStatus = SourceVerificationStatus.ENLACE_OFICIAL_LISTADO,
    val vigilanceFrequency: String = "Semanal",
    val technicalObservation: String = ""
)

data class JudicialVenue(
    val id: String,
    val name: String,
    val circunscripcion: String,
    val region: String,
    val city: String,
    val address: String,
    val phone: String,
    val services: String,
    val latitude: Double,
    val longitude: Double
)

object ParaguayLegalCatalog {

    val fueros = listOf(
        "Todos",
        "Constitucional",
        "Civil y Comercial",
        "Penal",
        "Laboral",
        "Niñez y Adolescencia",
        "Contencioso Administrativo",
        "Contrataciones Públicas",
        "Electoral y Municipal"
    )

    val normativeStates = listOf(
        "por_verificar",
        "publicada_no_vigente",
        "vigente",
        "vigente_con_modificaciones",
        "suspendida",
        "derogada_parcialmente",
        "derogada",
        "vigencia_agotada"
    )

    val editorialStates = listOf(
        "borrador",
        "en_revision",
        "publicado",
        "retirado"
    )

    const val CONGRESS_API_BASE = "https://datos.congreso.gov.py/opendata/api/data/"

    val officialPortals = listOf(
        OfficialLegalPortal(
            id = "gaceta_oficial",
            title = "Gaceta Oficial de la República",
            institution = "Presidencia de la República",
            category = "Publicación Oficial",
            url = "https://www.gacetaoficial.gov.py/",
            description = "Fuente de cotejo prioritario para verificar texto original, edición y fecha de publicación (CN Art. 213 y CC Art. 1).",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_1_GACETA_OFICIAL,
            vigilanceFrequency = "Cada día hábil",
            technicalObservation = "Cotejo obligatorio antes de validar vigencia."
        ),
        OfficialLegalPortal(
            id = "presidencia_decretos",
            title = "Portal de Normas y Decretos",
            institution = "Presidencia de la República",
            category = "Legislación",
            url = "https://decretos.presidencia.gov.py/",
            description = "Decretos del Poder Ejecutivo, datos de promulgación y marca de derogación.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria",
            technicalObservation = "Verificar documento original frente a Gaceta Oficial."
        ),
        OfficialLegalPortal(
            id = "presidencia_home",
            title = "Presidencia de la República",
            institution = "Poder Ejecutivo",
            category = "Institucional",
            url = "https://www.presidencia.gov.py/",
            description = "Portal institucional del Poder Ejecutivo de la República del Paraguay.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "bacn",
            title = "BACN — Leyes Paraguayas",
            institution = "Biblioteca y Archivo del Congreso Nacional",
            category = "Legislación",
            url = "https://www.bacn.gov.py/leyes-paraguayas",
            description = "Compilación digital oficial de leyes paraguayas, Constitución Nacional y códigos vigentes.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_2_COMPILACIONES,
            vigilanceFrequency = "Mensual (conciliación)"
        ),
        OfficialLegalPortal(
            id = "bacn_root",
            title = "BACN — Portal Principal",
            institution = "Biblioteca y Archivo del Congreso Nacional",
            category = "Legislación",
            url = "https://www.bacn.gov.py/",
            description = "Repositorio histórico y legislativo de la Biblioteca del Congreso.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_2_COMPILACIONES,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "csj_legislacion",
            title = "CSJ — Legislación",
            institution = "Corte Suprema de Justicia",
            category = "Legislación",
            url = "https://www.csj.gov.py/legislacion",
            description = "Leyes, decretos y compilaciones normativas publicadas por la Corte Suprema de Justicia.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_2_COMPILACIONES,
            vigilanceFrequency = "Mensual (conciliación)"
        ),
        OfficialLegalPortal(
            id = "pj_home",
            title = "Poder Judicial del Paraguay",
            institution = "Poder Judicial",
            category = "Institucional",
            url = "https://www.pj.gov.py/",
            description = "Portal institucional del Poder Judicial, circunscripciones, comunicados y servicios.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria"
        ),
        OfficialLegalPortal(
            id = "csj_portal",
            title = "CSJ — Portal Ciudadano y Profesional",
            institution = "Corte Suprema de Justicia",
            category = "Gestión",
            url = "https://www.csj.gov.py/portal",
            description = "Portal unificado de consultas de causas y sistemas jurisdiccionales.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria"
        ),
        OfficialLegalPortal(
            id = "csj_gestion",
            title = "CSJ — Gestión Jurisdiccional",
            institution = "Corte Suprema de Justicia",
            category = "Gestión",
            url = "https://www.csj.gov.py/gestion/",
            description = "Seguimiento jurisdiccional, estadística y gestión electrónica judicial.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria"
        ),
        OfficialLegalPortal(
            id = "csj_jurisprudencia",
            title = "CSJ — Jurisprudencia de Salas",
            institution = "Corte Suprema de Justicia",
            category = "Jurisprudencia",
            url = "https://www.csj.gov.py/jurisprudencia/",
            description = "Acuerdos y Sentencias de las Salas Constitucional, Civil y Penal.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "pj_base_jurisprudencia",
            title = "Base de Jurisprudencia CSJ",
            institution = "Poder Judicial",
            category = "Jurisprudencia",
            url = "https://www.pj.gov.py/contenido/2753-base-de-jurisprudencia-de-la-corte-suprema-de-justicia/2753",
            description = "Acceso institucional a la base de jurisprudencia de la CSJ.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "pj_acordadas",
            title = "Acordadas Digitales CSJ",
            institution = "Poder Judicial",
            category = "Legislación",
            url = "https://www.pj.gov.py/acordadas-digitales",
            description = "Acordadas de la CSJ, incluyendo plazos, feria judicial y trámite electrónico.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria"
        ),
        OfficialLegalPortal(
            id = "csj_reglamentaciones",
            title = "Reglamentaciones y Acordadas CSJ",
            institution = "Corte Suprema de Justicia",
            category = "Legislación",
            url = "https://www.csj.gov.py/par97017/reglamentaciones/modulos/consulta.asp?tipo=Acordada%29",
            description = "Módulo histórico de consulta de acordadas reglamentarias.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "pj_biblioteca_iij",
            title = "Biblioteca Virtual IIJ — Códigos Concordados",
            institution = "Instituto de Investigaciones Jurídicas CSJ",
            category = "Legislación",
            url = "https://www.pj.gov.py/ebook/",
            description = "Códigos concordados y digestos digitales; verificar disponibilidad y vigencia actualizada.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual",
            technicalObservation = "Verificar alcance y fecha de edición antes de citar."
        ),
        OfficialLegalPortal(
            id = "csj_login",
            title = "Expediente Judicial Electrónico",
            institution = "Aplicaciones CSJ",
            category = "Trámites",
            url = "https://apps.csj.gov.py/login",
            description = "Portal autenticado para abogados auxiliares de justicia.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Bajo demanda"
        ),
        OfficialLegalPortal(
            id = "csj_ingresos",
            title = "Ingresos Judiciales CSJ",
            institution = "Aplicaciones CSJ",
            category = "Trámites",
            url = "https://apps.csj.gov.py/ingresos-judiciales",
            description = "Liquidación de tasas judiciales, antecedentes y aranceles.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Bajo demanda"
        ),
        OfficialLegalPortal(
            id = "silpy",
            title = "SILpy — Sistema de Información Legislativa",
            institution = "Congreso Nacional",
            category = "Datos Abiertos",
            url = "https://silpy.congreso.gov.py/web/",
            description = "Seguimiento de proyectos de ley en trámite parlamentario (indexados aparte de leyes vigentes).",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_4_DATOS_ABIERTOS,
            vigilanceFrequency = "Diaria",
            technicalObservation = "Proyectos de ley nunca deben tratarse como normas promulgadas."
        ),
        OfficialLegalPortal(
            id = "congreso_api_v1",
            title = "API Datos Abiertos del Congreso",
            institution = "Congreso Nacional (CC BY 4.0)",
            category = "Datos Abiertos",
            url = "https://datos.congreso.gov.py/opendata/api",
            description = "Rutas documentadas: ley, ley/{id}, ley/anho/{año}, proyecto, proyecto/{id} (atribución CC BY 4.0).",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_4_DATOS_ABIERTOS,
            verificationStatus = SourceVerificationStatus.DOCUMENTADO_NO_PROBADO,
            vigilanceFrequency = "Diaria",
            technicalObservation = "API documentada; requiere prueba de conectividad y esquema antes de ingesta automática."
        ),
        OfficialLegalPortal(
            id = "congreso_api_v2",
            title = "Datos Abiertos Congreso v2",
            institution = "Congreso Nacional",
            category = "Datos Abiertos",
            url = "https://datosv2.congreso.gov.py/web/",
            description = "Portal que anuncia API REST legislativa; validar disponibilidad antes de integrar.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_4_DATOS_ABIERTOS,
            verificationStatus = SourceVerificationStatus.DOCUMENTADO_NO_PROBADO,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "senado",
            title = "Cámara de Senadores",
            institution = "Congreso Nacional",
            category = "Legislación",
            url = "https://www.senado.gov.py/",
            description = "Actividad legislativa, órdenes del día y sanciones.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria"
        ),
        OfficialLegalPortal(
            id = "diputados",
            title = "Cámara de Diputados",
            institution = "Congreso Nacional",
            category = "Legislación",
            url = "https://www.diputados.gov.py/",
            description = "Actividad legislativa, dictámenes de comisión y proyectos.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Diaria"
        ),
        OfficialLegalPortal(
            id = "dnit",
            title = "DNIT — Normativas Tributarias y Aduaneras",
            institution = "Dirección Nacional de Ingresos Tributarios",
            category = "Entes y Reguladores",
            url = "https://www.dnit.gov.py/web/portal-institucional/normativas",
            description = "Resoluciones generales, decretos tributarios y consultas vinculantes.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "bcp",
            title = "Banco Central del Paraguay",
            institution = "BCP",
            category = "Entes y Reguladores",
            url = "https://www.bcp.gov.py/",
            description = "Portal institucional del regulador financiero y monetario.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "bcp_resoluciones",
            title = "BCP — Resoluciones Financieras",
            institution = "Banco Central del Paraguay",
            category = "Entes y Reguladores",
            url = "https://www.bcp.gov.py/resoluciones",
            description = "Resoluciones del Directorio del BCP sobre bancos, financieras y seguros.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "conatel",
            title = "CONATEL — Telecomunicaciones",
            institution = "Comisión Nacional de Telecomunicaciones",
            category = "Entes y Reguladores",
            url = "https://www.conatel.gov.py/",
            description = "Reglamentos y resoluciones del sector telecomunicaciones.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "mtess",
            title = "MTESS — Normativa Laboral",
            institution = "Ministerio de Trabajo, Empleo y Seguridad Social",
            category = "Entes y Reguladores",
            url = "https://www.mtess.gov.py/",
            description = "Reglamentación laboral, salario mínimo y seguridad ocupacional.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "dncp",
            title = "DNCP — Contrataciones Públicas",
            institution = "Dirección Nacional de Contrataciones Públicas",
            category = "Entes y Reguladores",
            url = "https://www.contrataciones.gov.py/",
            description = "Portal de licitaciones y contratación pública (Ley 7021/2022 y reglamentaciones).",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "dncp_marco",
            title = "DNCP — Marco Legal",
            institution = "Dirección Nacional de Contrataciones Públicas",
            category = "Entes y Reguladores",
            url = "https://contrataciones.gov.py/buscador/marco-legal.html",
            description = "Buscador de leyes, decretos y resoluciones de contratación pública.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "mades",
            title = "MADES — Resoluciones Ambientales",
            institution = "Ministerio del Ambiente y Desarrollo Sostenible",
            category = "Entes y Reguladores",
            url = "https://www.mades.gov.py/resoluciones/",
            description = "Normativa ambiental y evaluaciones de impacto.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "seprelad",
            title = "SEPRELAD — Prevención de Lavado",
            institution = "Secretaría de Prevención de Lavado de Dinero",
            category = "Entes y Reguladores",
            url = "https://www.seprelad.gov.py/resoluciones/",
            description = "Resoluciones ALA/CFT aplicables a sujetos obligados, bancos y abogados.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "dinapi",
            title = "DINAPI — Propiedad Intelectual",
            institution = "Dirección Nacional de Propiedad Intelectual",
            category = "Entes y Reguladores",
            url = "https://www.dinapi.gov.py/resoluciones/",
            description = "Resoluciones de marcas, patentes y derecho de autor.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "conacom",
            title = "CONACOM — Defensa de la Competencia",
            institution = "Comisión Nacional de la Competencia",
            category = "Entes y Reguladores",
            url = "https://conacom.gov.py/normativa/",
            description = "Normativa y resoluciones sobre concentraciones y prácticas restrictivas.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "mitic_res",
            title = "MITIC — Resoluciones y Marco Digital",
            institution = "Ministerio de Tecnologías de la Información y Comunicación",
            category = "Entes y Reguladores",
            url = "https://mitic.gov.py/resoluciones/",
            description = "Resoluciones sobre firma digital, gobierno electrónico y ciberseguridad.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "mitic_marco",
            title = "MITIC — Marco Legal Digital",
            institution = "MITIC",
            category = "Entes y Reguladores",
            url = "https://mitic.gov.py/marco-legal/",
            description = "Compilación normativa de servicios de confianza y tecnología.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "incoop",
            title = "INCOOP — Normativa Cooperativa",
            institution = "Instituto Nacional de Cooperativismo",
            category = "Entes y Reguladores",
            url = "https://www.incoop.gov.py/?page_id=7944",
            description = "Resoluciones y marcos regulatorios para cooperativas.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "ips_res",
            title = "IPS — Resoluciones Previsionales",
            institution = "Instituto de Previsión Social",
            category = "Entes y Reguladores",
            url = "https://portal.ips.gov.py/sistemas/ipsportal/resoluciones.php",
            description = "Resoluciones del Consejo de Administración; validar fechas y metadatos anómalos.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal",
            technicalObservation = "Validar fechas y metadatos anómalos antes de ingerir."
        ),
        OfficialLegalPortal(
            id = "catastro",
            title = "Catastro — Resoluciones",
            institution = "Servicio Nacional de Catastro",
            category = "Entes y Reguladores",
            url = "https://www.catastro.gov.py/resoluciones",
            description = "Normativa técnica y registral catastral.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "sedeco",
            title = "SEDECO — Defensa del Consumidor",
            institution = "Secretaría de Defensa del Consumidor",
            category = "Entes y Reguladores",
            url = "https://sedeco.gov.py/category/sin-categoria/page/6/",
            description = "Listado paginado de resoluciones y actuaciones de protección al consumidor.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal",
            technicalObservation = "Listado paginado; no asumir índice completo."
        ),
        OfficialLegalPortal(
            id = "mre_tratados",
            title = "MRE — Tratados Internacionales",
            institution = "Ministerio de Relaciones Exteriores",
            category = "Tratados e Internacional",
            url = "https://www.mre.gov.py/tratados/public_web/Tratadosv2.aspx",
            description = "Base de tratados internacionales aprobados y ratificados (CN Art. 137 y 141).",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "tpr_mercosur",
            title = "TPR MERCOSUR — Laudos Arbitrales",
            institution = "Tribunal Permanente de Revisión",
            category = "Tratados e Internacional",
            url = "https://www.tprmercosur.org/es/cmped_pub_laudos.htm",
            description = "Laudos arbitrales y opiniones consultivas del MERCOSUR.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "contraloria",
            title = "Contraloría General de la República",
            institution = "CGR",
            category = "Institucional",
            url = "https://www.contraloria.gov.py/",
            description = "Normativa de control público, auditoría y declaraciones juradas.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "ministerio_publico",
            title = "Ministerio Público",
            institution = "Fiscalía General del Estado",
            category = "Institucional",
            url = "https://www.ministeriopublico.gov.py/",
            description = "Instructivos generales, normativa penal y guías institucionales.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Semanal"
        ),
        OfficialLegalPortal(
            id = "mdp",
            title = "Ministerio de la Defensa Pública",
            institution = "MDP",
            category = "Institucional",
            url = "https://www.mdp.gov.py/",
            description = "Información institucional de defensa pública.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "tsje",
            title = "TSJE — Justicia Electoral",
            institution = "Tribunal Superior de Justicia Electoral",
            category = "Electoral y Municipal",
            url = "https://www.tsje.gov.py/",
            description = "Normativa electoral y resoluciones del TSJE.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "tsje_biblioteca",
            title = "TSJE — Biblioteca Electoral",
            institution = "TSJE",
            category = "Electoral y Municipal",
            url = "https://tsje.gov.py/biblioteca.html",
            description = "Publicaciones y compendios electorales.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "jem",
            title = "Jurado de Enjuiciamiento de Magistrados",
            institution = "JEM",
            category = "Institucional",
            url = "https://www.jem.gov.py/",
            description = "Normativa institucional sobre enjuiciamiento de magistrados y fiscales.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "muni_asuncion",
            title = "Municipalidad de Asunción — Ordenanzas",
            institution = "Municipalidad de Asunción",
            category = "Electoral y Municipal",
            url = "https://www.asuncion.gov.py/ordenanzas",
            description = "Compendio parcial de ordenanzas municipales de la Capital.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "jma_asuncion",
            title = "Junta Municipal de Asunción — Ordenanzas",
            institution = "Junta Municipal de Asunción",
            category = "Electoral y Municipal",
            url = "https://jma.gov.py/ordenanzas/",
            description = "Ordenanzas y resoluciones de la Junta Municipal.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "una_home",
            title = "Universidad Nacional de Asunción",
            institution = "UNA",
            category = "Académico y Estatutos",
            url = "https://www.una.py/",
            description = "Portal institucional de la Universidad Nacional de Asunción.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "una_disposiciones",
            title = "UNA — Disposiciones Legales",
            institution = "Universidad Nacional de Asunción",
            category = "Académico y Estatutos",
            url = "https://www.una.py/la-universidad/disposiciones-legales",
            description = "Estatutos, reglamentos y normativa universitaria.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "una_csu",
            title = "Consejo Superior Universitario UNA",
            institution = "UNA",
            category = "Académico y Estatutos",
            url = "https://csu.una.py/",
            description = "Actos administrativos del Consejo Superior Universitario.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "info_publica",
            title = "Portal Unificado de Información Pública",
            institution = "Estado Paraguayo",
            category = "Institucional",
            url = "https://informacionpublica.paraguay.gov.py/",
            description = "Solicitudes y acceso a información pública (Ley 5282/14).",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        ),
        OfficialLegalPortal(
            id = "paraguay_gov",
            title = "Portal Oficial del Estado Paraguayo",
            institution = "MITIC / Estado",
            category = "Institucional",
            url = "https://www.paraguay.gov.py/",
            description = "Guía general de trámites y portales del Estado.",
            hierarchyLevel = SourceHierarchyLevel.NIVEL_3_ORGANO_EMISOR,
            vigilanceFrequency = "Mensual"
        )
    )

    val judicialVenues = listOf(
        JudicialVenue(
            id = "palacio_asuncion",
            name = "Palacio de Justicia de Asunción (CSJ)",
            circunscripcion = "1ª Circunscripción — Capital",
            region = "Capital y Central",
            city = "Asunción",
            address = "Avda. Carlos Antonio López e/ Testanova y Dr. Mariano Molas",
            phone = "+595 21 439 4000 · Infojusticia 0800-118-100",
            services = "Corte Suprema de Justicia, Salas Constitucional/Civil/Penal, Tribunales y Juzgados de Capital",
            latitude = -25.2903,
            longitude = -57.6512
        ),
        JudicialVenue(
            id = "san_lorenzo",
            name = "Palacio de Justicia de San Lorenzo",
            circunscripcion = "16ª Circunscripción — Central",
            region = "Capital y Central",
            city = "San Lorenzo",
            address = "Ruta Mcal. Estigarribia y Saturio Ríos",
            phone = "+595 21 577 800",
            services = "Sede central del Departamento Central: Juzgados Civiles, Penales, Laborales y Niñez",
            latitude = -25.3426,
            longitude = -57.5089
        ),
        JudicialVenue(
            id = "luque",
            name = "Juzgados de Luque",
            circunscripcion = "16ª Circunscripción — Central",
            region = "Capital y Central",
            city = "Luque",
            address = "Calle Sportivo Luqueño y Balderrama",
            phone = "+595 21 642 350",
            services = "Juzgados de Primera Instancia y Juzgado de Paz",
            latitude = -25.2667,
            longitude = -57.4867
        ),
        JudicialVenue(
            id = "cde",
            name = "Palacio de Justicia de Ciudad del Este",
            circunscripcion = "6ª Circunscripción — Alto Paraná",
            region = "Región Oriental",
            city = "Ciudad del Este",
            address = "Avda. Bernardino Caballero y Rogelio Benítez, Área 1",
            phone = "+595 61 501 235",
            services = "Tribunales de Apelación y Juzgados de Primera Instancia de Alto Paraná",
            latitude = -25.5163,
            longitude = -54.6111
        ),
        JudicialVenue(
            id = "encarnacion",
            name = "Palacio de Justicia de Encarnación",
            circunscripcion = "3ª Circunscripción — Itapúa",
            region = "Región Oriental",
            city = "Encarnación",
            address = "Calle Jorge Memmel y Cerro Corá",
            phone = "+595 71 202 800",
            services = "Tribunales de Apelación, Juzgados Civiles, Penales y Niñez de Itapúa",
            latitude = -27.3306,
            longitude = -55.8667
        ),
        JudicialVenue(
            id = "villarrica",
            name = "Palacio de Justicia de Villarrica",
            circunscripcion = "2ª Circunscripción — Guairá",
            region = "Región Oriental",
            city = "Villarrica",
            address = "Mcal. Estigarribia y R.I. 2 de Mayo",
            phone = "+595 541 42 560",
            services = "Sede Judicial de Guairá, Tribunales y Juzgados de Paz",
            latitude = -25.7495,
            longitude = -56.4352
        ),
        JudicialVenue(
            id = "coronel_oviedo",
            name = "Palacio de Justicia de Coronel Oviedo",
            circunscripcion = "7ª Circunscripción — Caaguazú",
            region = "Región Oriental",
            city = "Coronel Oviedo",
            address = "Avda. Defensores del Chaco y Juan E. O'Leary",
            phone = "+595 521 202 450",
            services = "Sede Judicial de Caaguazú",
            latitude = -25.4444,
            longitude = -56.4403
        ),
        JudicialVenue(
            id = "concepcion",
            name = "Palacio de Justicia de Concepción",
            circunscripcion = "4ª Circunscripción — Concepción",
            region = "Norte y Chaco",
            city = "Concepción",
            address = "Presidente Franco y Mariscal López",
            phone = "+595 331 242 230",
            services = "Tribunales y Juzgados de Primera Instancia de Concepción",
            latitude = -23.4064,
            longitude = -57.4411
        ),
        JudicialVenue(
            id = "pjc",
            name = "Palacio de Justicia de Pedro Juan Caballero",
            circunscripcion = "5ª Circunscripción — Amambay",
            region = "Norte y Chaco",
            city = "Pedro Juan Caballero",
            address = "Avda. Tte. Herrero y Blas Garay",
            phone = "+595 336 272 190",
            services = "Sede Judicial de Amambay",
            latitude = -22.5472,
            longitude = -55.7333
        ),
        JudicialVenue(
            id = "pilar",
            name = "Palacio de Justicia de Pilar",
            circunscripcion = "8ª Circunscripción — Ñeembucú",
            region = "Región Oriental",
            city = "Pilar",
            address = "14 de Mayo y Juan B. Alberdi",
            phone = "+595 786 232 140",
            services = "Sede Judicial de Ñeembucú",
            latitude = -26.8686,
            longitude = -58.2939
        ),
        JudicialVenue(
            id = "caacupe",
            name = "Palacio de Justicia de Caacupé",
            circunscripcion = "13ª Circunscripción — Cordillera",
            region = "Región Oriental",
            city = "Caacupé",
            address = "Ruta PY02 Km 54, Barrio Tupãsy Ykuá",
            phone = "+595 511 242 600",
            services = "Sede Judicial de Cordillera",
            latitude = -25.3858,
            longitude = -57.1408
        ),
        JudicialVenue(
            id = "villa_hayes",
            name = "Palacio de Justicia de Villa Hayes",
            circunscripcion = "14ª Circunscripción — Presidente Hayes",
            region = "Norte y Chaco",
            city = "Villa Hayes",
            address = "Avda. Mcal. López y Tte. Fleitas",
            phone = "+595 226 262 310",
            services = "Sede Judicial del Bajo Chaco",
            latitude = -25.0931,
            longitude = -57.5236
        ),
        JudicialVenue(
            id = "filadelfia",
            name = "Palacio de Justicia de Filadelfia",
            circunscripcion = "17ª Circunscripción — Boquerón",
            region = "Norte y Chaco",
            city = "Filadelfia",
            address = "Avda. Hindenburg e/ Trébol",
            phone = "+595 491 432 210",
            services = "Sede Judicial del Chaco Central",
            latitude = -22.3394,
            longitude = -60.0314
        )
    )
}
