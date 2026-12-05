package ar.edu.utn.donatrack.mappers;

import ar.edu.utn.donatrack.dto.IncentivosDtos.MetricaMensual;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Gráfico histórico del panel de impacto del donante (Flujo 8). */
class PanelDonanteHistoricoTest {

    @Test void ordenaLosMesesYCompletaLosHuecosEnCero() {
        var barras = PanelDonanteMapper.historicoMensual(List.of(
                new MetricaMensual("2026-03", 4, 40, 2),
                new MetricaMensual("2026-01", 2, 20, 1)));

        assertEquals(List.of("2026-01", "2026-02", "2026-03"), periodos(barras));
        assertEquals(List.of(2, 0, 4), valores(barras, "donaciones"));
        assertEquals(List.of(50, 0, 100), valores(barras, "porcentaje"));
        assertEquals("ene 2026", barras.get(0).get("etiqueta"));
    }

    @Test void muestraComoMaximoLosUltimosDoceMeses() {
        List<MetricaMensual> desglose = new ArrayList<>();
        for (int mes = 1; mes <= 12; mes++) desglose.add(new MetricaMensual(String.format("2025-%02d", mes), 1, 10, 1));
        desglose.add(new MetricaMensual("2026-06", 2, 20, 1));

        var barras = PanelDonanteMapper.historicoMensual(desglose);

        assertEquals(PanelDonanteMapper.MESES_HISTORICO, barras.size());
        assertEquals("2025-07", barras.get(0).get("periodo"));
        assertEquals("2026-06", barras.get(barras.size() - 1).get("periodo"));
    }

    @Test void ignoraPeriodosInvalidosYSinDatosNoHayBarras() {
        assertTrue(PanelDonanteMapper.historicoMensual(List.of()).isEmpty());
        assertTrue(PanelDonanteMapper.historicoMensual(List.of(new MetricaMensual("sin fecha", 3, 0, 0))).isEmpty());

        var barras = PanelDonanteMapper.historicoMensual(List.of(
                new MetricaMensual("2026-05", 0, 0, 0), new MetricaMensual(null, 9, 0, 0)));
        assertEquals(List.of(0), valores(barras, "porcentaje"));
    }

    private static List<Object> periodos(List<Map<String, Object>> barras) {
        return barras.stream().map(b -> b.get("periodo")).toList();
    }

    private static List<Object> valores(List<Map<String, Object>> barras, String clave) {
        return barras.stream().map(b -> b.get(clave)).toList();
    }
}
