package ar.edu.utn.donatrack;

import ar.edu.utn.donatrack.dto.ApiDtos;
import ar.edu.utn.donatrack.dto.IncentivosDtos;
import ar.edu.utn.donatrack.dto.donante.DonanteHumanoResponse;
import ar.edu.utn.donatrack.services.AutenticacionApiService;
import ar.edu.utn.donatrack.services.DonacionesApiService;
import ar.edu.utn.donatrack.services.IncentivosApiService;
import ar.edu.utn.donatrack.services.LogisticaApiService;
import ar.edu.utn.donatrack.services.NotificacionesApiService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDate;
import java.util.List;
import static org.hamcrest.Matchers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Ranking con nombres (fase 8.2): el nombre sale de Donaciones y, si no aparece, se muestra el id. */
@SpringBootTest
@AutoConfigureMockMvc
class RankingNombresMvcTest {
    @Autowired MockMvc mvc;
    @MockBean DonacionesApiService donaciones;
    @MockBean IncentivosApiService incentivos;
    @MockBean AutenticacionApiService auth;
    @MockBean LogisticaApiService logistica;
    @MockBean NotificacionesApiService notificaciones;

    @Test void rankingMuestraNombreSinExponerIdentificadores() throws Exception {
        when(incentivos.ranking()).thenReturn(List.of(new ApiDtos.Ranking(7L, 8), new ApiDtos.Ranking(99L, 3)));
        when(donaciones.listarHumanos()).thenReturn(List.of(new DonanteHumanoResponse(7L, "Ana", "Prueba", "DNI", "12345678", List.of(), "APROBADO")));
        when(donaciones.listarJuridicos()).thenReturn(List.of());
        mvc.perform(get("/admin/dashboard/rankings").session(TestSesiones.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ana Prueba")))
                .andExpect(content().string(containsString("Nombre no disponible")));
        verify(donaciones, times(1)).listarHumanos();
        verify(donaciones, times(1)).listarJuridicos();
    }

    @Test void podioUsaSingularYNoMuestraTablaVaciaConPocosDonantes() throws Exception {
        when(incentivos.ranking()).thenReturn(List.of(new ApiDtos.Ranking(7L, 1)));
        mvc.perform(get("/admin/dashboard/rankings").session(TestSesiones.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 misión")))
                .andExpect(content().string(not(containsString("1 misiones"))))
                .andExpect(content().string(not(containsString("Misiones resueltas"))));
    }

    @Test void tablaApareceSoloConDonantesFueraDelPodio() throws Exception {
        when(incentivos.ranking()).thenReturn(List.of(new ApiDtos.Ranking(1L, 5), new ApiDtos.Ranking(2L, 4),
                new ApiDtos.Ranking(3L, 3), new ApiDtos.Ranking(4L, 2)));
        mvc.perform(get("/admin/dashboard/rankings").session(TestSesiones.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("5 misiones")))
                .andExpect(content().string(containsString("Misiones resueltas")));
    }

    @Test void pestaniaDelRankingMuestraElMesEnCurso() throws Exception {
        String mes = ar.edu.utn.donatrack.controllers.IncentivosController.mesActual();
        assertThat(mes).matches("[A-ZÁÉÍÓÚ][a-záéíóú]+ \\d{4}");
        mvc.perform(get("/admin/dashboard/rankings").session(TestSesiones.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(mes)));
        mvc.perform(get("/admin/dashboard/incentivos/historial").session(TestSesiones.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(mes)));
    }

    @Test void historialListaPosicionesConEstiloPropio() throws Exception {
        when(incentivos.historialRankings()).thenReturn(List.of(new IncentivosDtos.RankingHistorico(1L, LocalDate.of(2026, 11, 1),
                List.of(new IncentivosDtos.Posicion(1, 7L, 2)))));
        mvc.perform(get("/admin/dashboard/incentivos/historial").session(TestSesiones.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ranking-historial-lista\"")))
                .andExpect(content().string(containsString("Posición 1")));
    }
}
