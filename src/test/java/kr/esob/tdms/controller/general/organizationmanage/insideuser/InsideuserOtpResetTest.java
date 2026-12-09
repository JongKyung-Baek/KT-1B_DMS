package kr.esob.tdms.controller.general.organizationmanage.insideuser;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import kr.esob.tdms.commonlogic.value.StatusYn;
import kr.esob.tdms.commonlogic.form.FormInfoService;
import kr.esob.tdms.commonlogic.grid.GridInfoService;
import kr.esob.tdms.commonlogic.grid.GridInfoVO;
import kr.esob.tdms.commonlogic.message.Prop;
import kr.esob.tdms.commonlogic.toolbar.ToolbarInfoService;
import kr.esob.tdms.controller.login.MfaStore;
import kr.esob.tdms.controller.login.UserVO;
import net.sf.json.JSONArray;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InsideuserOtpResetTest {
    @Test void resetRequiresAdministratorAndUsesSelectedAccountOnly() {
        InsideuserController controller = new InsideuserController();
        controller.mfaStore = mock(MfaStore.class);
        UserVO actor = new UserVO();
        actor.setRoleGroup("RG_009");
        var auth = new UsernamePasswordAuthenticationToken(actor, null, Collections.emptyList());
        assertThrows(AccessDeniedException.class, () -> controller.resetOtp("U2", auth));
        assertThrows(AccessDeniedException.class, () -> controller.resetOtp("U2", null));
        verifyNoInteractions(controller.mfaStore);
        actor.setRoleGroup("RG_001");
        when(controller.mfaStore.reset("U2")).thenReturn(true);
        assertTrue(controller.resetOtp("U2", auth).isSuccess());
        verify(controller.mfaStore).reset("U2");
        verifyNoMoreInteractions(controller.mfaStore);
    }

    @Test void resetColumnIsPerRowAdminOnlyAndDoesNotMutateStoredGridMetadata() throws Exception {
        var controller = new InsideuserController();
        var grids = mock(GridInfoService.class);
        var forms = mock(FormInfoService.class);
        var toolbars = mock(ToolbarInfoService.class);
        var messages = mock(Prop.class);
        ReflectionTestUtils.setField(controller, "gridService", grids);
        ReflectionTestUtils.setField(controller, "formService", forms);
        ReflectionTestUtils.setField(controller, "toolbarService", toolbars);
        ReflectionTestUtils.setField(controller, "prop", messages);
        var userColumn = new GridInfoVO();
        userColumn.setName("userId");
        userColumn.setWidth(10);
        List<GridInfoVO> storedColumns = List.of(userColumn);
        when(grids.selectGridInfo("gridInsideUserList")).thenReturn(storedColumns);
        when(forms.selectFormInfo("formInsideUser")).thenReturn(List.of());
        when(toolbars.selectToolbarInfo("toolbarInsideUser")).thenReturn(List.of());
        when(messages.msg("feature.mfa.reset.button")).thenReturn("OTP 초기화");

        var admin = new UserVO();
        admin.setRoleGroup("RG_001");
        var auth = new UsernamePasswordAuthenticationToken(admin, null, Collections.emptyList());
        var model = new ExtendedModelMap();
        controller.home(model, auth);
        var columns = (JSONArray) model.get("gridInfo");
        assertEquals(2, columns.size());
        var action = columns.getJSONObject(1);
        assertEquals("otpResetAction", action.getString("name"));
        assertEquals("OTP 초기화", action.getString("label"));
        assertEquals("#NO_QUOT#formatUserOtpReset#NO_QUOT#", action.getString("formatter"));
        assertEquals("center", action.getString("align"));
        assertEquals(132, action.getInt("width"));
        assertTrue(action.getBoolean("fixed"));
        assertFalse(action.getBoolean("resizable"));
        assertFalse(action.getBoolean("sortable"));
        assertEquals(170, columns.getJSONObject(0).getInt("width"));
        assertEquals(10, userColumn.getWidth());
        assertEquals(1, storedColumns.size());

        // Same controller / source metadata, but no action column for non-administrators.
        admin.setRoleGroup("RG_009");
        controller.home(model, auth);
        assertEquals(false, model.get("canResetOtp"));
        assertEquals(1, ((JSONArray) model.get("gridInfo")).size());
        assertEquals(170, ((JSONArray) model.get("gridInfo")).getJSONObject(0).getInt("width"));
        controller.home(model, null);
        assertEquals(1, ((JSONArray) model.get("gridInfo")).size());
    }

    @Test void legacyAndPixelMetadataUseTheSameReadableWidthsWithoutChangingOtherColumns() throws Exception {
        var controller = new InsideuserController();
        var grids = mock(GridInfoService.class);
        var forms = mock(FormInfoService.class);
        var toolbars = mock(ToolbarInfoService.class);
        ReflectionTestUtils.setField(controller, "gridService", grids);
        ReflectionTestUtils.setField(controller, "formService", forms);
        ReflectionTestUtils.setField(controller, "toolbarService", toolbars);
        when(forms.selectFormInfo("formInsideUser")).thenReturn(List.of());
        when(toolbars.selectToolbarInfo("toolbarInsideUser")).thenReturn(List.of());
        var expected = Map.of("userId", 170, "userNm", 100, "deptNm", 145,
                "positionNm", 170, "clearanceGradeNm", 130, "lastLoginDt", 115,
                "accountLockYn", 110, "loginCount", 130, "roleGroup", 110);
        for (int storedWidth : new int[]{10, 14, 150}) {
            var stored = new ArrayList<GridInfoVO>();
            expected.forEach((name, width) -> {
                var column = new GridInfoVO();
                column.setName(name);
                column.setWidth(storedWidth);
                column.setLabel(name);
                column.setSortable(StatusYn.Y);
                stored.add(column);
            });
            var hidden = new GridInfoVO();
            hidden.setName("userCd");
            hidden.setHidden(StatusYn.Y);
            stored.add(hidden);
            var extra = new GridInfoVO();
            extra.setName("extraColumn");
            extra.setWidth(180);
            stored.add(extra);
            when(grids.selectGridInfo("gridInsideUserList")).thenReturn(stored);
            var model = new ExtendedModelMap();
            controller.home(model, null);
            var columns = (JSONArray) model.get("gridInfo");
            for (int i = 0; i < expected.size(); i++) {
                var column = columns.getJSONObject(i);
                assertEquals(expected.get(column.getString("name")).intValue(), column.getInt("width"));
                assertEquals(column.getString("name"), column.getString("label"));
                assertTrue(column.getBoolean("sortable"));
                assertEquals(storedWidth, stored.get(i).getWidth());
            }
            assertTrue(columns.getJSONObject(9).getBoolean("hidden"));
            assertEquals(0, columns.getJSONObject(9).getInt("width"));
            assertEquals(180, columns.getJSONObject(10).getInt("width"));
        }
    }
}
