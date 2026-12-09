package kr.esob.tdms.controller.general.organizationmanage.insideuser;


import com.fasterxml.jackson.core.JsonProcessingException;
import kr.esob.tdms.commonlogic.abstractclass.AbstractController;
import kr.esob.tdms.commonlogic.combo.ComboDao;
import kr.esob.tdms.commonlogic.combo.ComboInfoVO;
import kr.esob.tdms.commonlogic.combo.ComboService;
import kr.esob.tdms.commonlogic.grid.GridResultVO;
import kr.esob.tdms.commonlogic.grid.GridInfoVO;
import kr.esob.tdms.commonlogic.result.ResultVO;
import kr.esob.tdms.controller.general.organizationmanage.auditlog.AuditLogService;
import kr.esob.tdms.controller.login.UserVO;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import javax.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RequestMapping("/general/organizationmanage/insideuser")
@Controller
public class InsideuserController extends AbstractController {

	// DB grid widths are legacy relative weights. Use one pixel scale on this
	// page so a dynamically added action cannot consume the other columns.
	private static final Map<String, Integer> USER_COLUMN_WIDTHS = Map.of(
			"userId", 170, "userNm", 100, "deptNm", 145,
			"positionNm", 170, "clearanceGradeNm", 130, "lastLoginDt", 115,
			"accountLockYn", 110, "loginCount", 130, "roleGroup", 110);

	@Inject
	InsideuserService service;

	@Inject
	kr.esob.tdms.controller.login.MfaStore mfaStore;

	private boolean canResetOtp(Authentication actor) {
		return actor != null && actor.isAuthenticated() && actor.getPrincipal() instanceof UserVO
				&& "RG_001".equals(((UserVO) actor.getPrincipal()).getRoleGroup());
	}

	@Autowired
	ComboService comboService;

	@Inject
	ComboDao comboDao;

	@Inject
	AuditLogService auditLogService;

	@RequestMapping(value="/")
	public String home(Model model, Authentication actor) throws JsonProcessingException {
		boolean otpResetAllowed = canResetOtp(actor);
		model.addAttribute("canResetOtp", otpResetAllowed);
		model.addAttribute("formInfo", JSONArray.fromObject(formService.selectFormInfo("formInsideUser")));
		model.addAttribute("toolbarInfo", JSONArray.fromObject(toolbarService.selectToolbarInfo("toolbarInsideUser")));
		JSONArray columns = JSONArray.fromObject(gridService.selectGridInfo("gridInsideUserList"));
		for (int i = 0; i < columns.size(); i++) {
			JSONObject column = columns.getJSONObject(i);
			Integer width = USER_COLUMN_WIDTHS.get(column.getString("name"));
			if (width != null && !column.getBoolean("hidden")) {
				column.put("width", width);
			}
		}
		if (otpResetAllowed) {
			GridInfoVO otpReset = new GridInfoVO();
			otpReset.setName("otpResetAction");
			otpReset.setColumnId("otpResetAction");
			otpReset.setLabel(prop.msg("feature.mfa.reset.button"));
			otpReset.setWidth(132);
			otpReset.setAlign("center");
			otpReset.setFormatter("formatUserOtpReset");
			JSONObject action = JSONObject.fromObject(otpReset);
			action.put("fixed", true);
			action.put("resizable", false);
			columns.add(action);
		}
		model.addAttribute("gridInfo", columns);

		return "general/organizationmanage/insideuser/insideuserList";
	}

	@RequestMapping("/selectList")
	public @ResponseBody GridResultVO selectList(InsideuserListParam param) throws Exception {
		GridResultVO result = commonSelectList(param, service);
		return result;
	}

	@PostMapping("/update")
	public @ResponseBody ResultVO update(@RequestBody UserVO userVo) throws Exception {
		return service.updateUnlock(userVo);
	}

	@PostMapping("/resetPwd")
	public @ResponseBody ResultVO resetPwd(@RequestBody UserVO userVo) throws Exception {
		return service.resetPwd(userVo);
	}

	@PostMapping("/resetOtp")
	public @ResponseBody ResultVO resetOtp(@org.springframework.web.bind.annotation.RequestParam String userCd, Authentication actor) {
		if (!canResetOtp(actor)) throw new org.springframework.security.access.AccessDeniedException("Administrator required");
		ResultVO result = new ResultVO();
		result.setSuccess(mfaStore.reset(userCd));
		return result;
	}

	@RequestMapping(value= {"/registerUserPopup", "/editUserPopup"})
	public String registerUser(Model model ,UserPopupParam param) throws JsonProcessingException {

		UserListVO info = null;
		String saveFlag = null;


		List<ComboInfoVO> deptCombo = new ArrayList<ComboInfoVO>();
		ComboInfoVO tempDeptCombo = new ComboInfoVO();
		tempDeptCombo.setComboLabel(prop.msg("feature.organization.common.selectPrompt")); // 부서
		tempDeptCombo.setComboVal("");
		deptCombo.add(tempDeptCombo);

		model.addAttribute("noSelect_dept", deptCombo);


		List<ComboInfoVO> positionCombo = new ArrayList<ComboInfoVO>();
		ComboInfoVO tempPositionCombo = new ComboInfoVO();
		tempPositionCombo.setComboLabel(prop.msg("feature.organization.common.selectPrompt")); // 직급
		tempPositionCombo.setComboVal("");
		positionCombo.add(tempPositionCombo);

		model.addAttribute("noSelect_position", positionCombo);


		List<ComboInfoVO> roleGroupCombo = new ArrayList<ComboInfoVO>();
		ComboInfoVO tempRoleGroupCombo = new ComboInfoVO();
		tempRoleGroupCombo.setComboLabel(prop.msg("feature.organization.common.selectPrompt")); // 사용자 권한
		tempRoleGroupCombo.setComboVal("");
		roleGroupCombo.add(tempRoleGroupCombo);

		model.addAttribute("noSelect_roleGroup", roleGroupCombo);

		// 배포 권한/사업장 선택 UI 미사용 처리
//		List<ComboInfoVO> distributionAuthCombo = new ArrayList<ComboInfoVO>();
//		ComboInfoVO tempDistributionAuthCombo = new ComboInfoVO();
//		tempDistributionAuthCombo.setComboLabel("선택하세요"); // 배포 권한
//		tempDistributionAuthCombo.setComboVal("");
//		distributionAuthCombo.add(tempDistributionAuthCombo);
//
//		model.addAttribute("noSelect_distributionAuth", distributionAuthCombo);
//
//		model.addAttribute("businessAreaCd", comboDao.selectComboListByCd("businessAreaCd"));
//		model.addAttribute("distributionAuthCd", comboDao.selectComboListByCd("distributionAuthCd"));

		if(null == param.getUserCd()) {
			info = new UserListVO();
			saveFlag = "I"; // 새로운 데이터  (생성)
		}
		else {
			info = service.selectUser(param.getUserCd());
			saveFlag = "U"; // 이미 있는 데이터 (수정)
		}

		model.addAttribute("info", info);
		model.addAttribute("saveFlag", saveFlag);


		return "general/organizationmanage/insideuser/registerUserPopup";
	}

	@PostMapping(value="/saveRegisterUser")
	public @ResponseBody ResultVO saveRegisterUser(MultipartHttpServletRequest multipartHttpServletRequest, Authentication authentication) throws Exception {
		ResultVO result = service.saveRegsiterUser(multipartHttpServletRequest);

		if (result.isSuccess() && "E".equals(multipartHttpServletRequest.getParameter("saveFlag")) && authentication != null
				&& authentication.getPrincipal() instanceof UserVO) {
			UserVO userVo = (UserVO) authentication.getPrincipal();
			auditLogService.insertAuditLog("changePassword", userVo.getUserId(), userVo.getUserNm(), multipartHttpServletRequest);
		}

		return result;
	}
















}
