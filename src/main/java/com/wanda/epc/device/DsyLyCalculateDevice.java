package com.wanda.epc.device;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wanda.epc.common.RedisUtil;
import com.wanda.epc.dto.LyCalculateDto;
import com.wanda.epc.mapper.LyCalculateMapper;
import com.wanda.epc.param.DeviceMessage;
import com.wanda.epc.util.ConvertUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @program: iot_epc
 * @description: 大商业冷站点位计算
 * @author: liurs
 * @create: 2022-11-08 10:09
 **/
@Slf4j
@Service
public class DsyLyCalculateDevice extends BaseDevice {

    private final static Logger logger = LoggerFactory.getLogger(DsyLyCalculateDevice.class);

    Map<String, DeviceMessage> deviceEqIdParamMap = new HashMap<String, DeviceMessage>();

    @Autowired
    private LyCalculateMapper lyCalculateMapper;


    @Value("${epc.gcId}")
    private String gcId;

    @Autowired
    CommonDevice commonDevice;

    @Autowired
    RedisUtil redisUtil;

    @Override
    public void sendMessage(DeviceMessage dm) {
        if (dm != null) {
            commonDevice.sendMessage(dm);
        }

    }

    @Override
    public boolean processData() {
        QueryWrapper<LyCalculateDto> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("business_format",1);
        List<LyCalculateDto> lyCalculateDto = lyCalculateMapper.selectList(queryWrapper);
        if (!CollectionUtils.isEmpty(lyCalculateDto)){
            //冷站瞬时总供冷量
            String coolingCapacityValue = coolingCapacityInstantaneous(lyCalculateDto);
            //冷站上一小时累计能耗
            energyConsumptionLastHour(lyCalculateDto);
            //冷机组COP
            coolerCOP(coolingCapacityValue,lyCalculateDto);
            //冷站整体COP
            ColdStationCOP(coolingCapacityValue, lyCalculateDto);
            return true;
        }
        logger.info("【大商业】未绑点,不计算");
        return true;
    }

    @PostConstruct
    public void redisRun() {
        Set<String> keys = redisUtil.scan("data.Pj" + gcId + ".*");
        if (!CollectionUtils.isEmpty(keys)) {
            for (String key : keys) {
                DeviceMessage deviceMessage = JSON.parseObject(JSON.toJSONString(redisUtil.get(key)), DeviceMessage.class);
                if (StringUtils.isNotEmpty(deviceMessage.getEqId()) &&StringUtils.isNotEmpty(deviceMessage.getParamName())){
                    String eqIdParam = deviceMessage.getEqId()+"_"+deviceMessage.getParamName();
                    deviceEqIdParamMap.put(eqIdParam,deviceMessage);
                }
            }
        }
    }

    /***
     * @program:
     * @description: 冷站瞬时总供冷量
     */
    private String coolingCapacityInstantaneous(List<LyCalculateDto> lyCalculateDto){
        BigDecimal result = new BigDecimal("0.00");
        LyCalculateDto coolP = lyCalculateDto
                .stream()
                .filter(dto -> dto.getParamName().equals("coolP"))
                .findFirst()
                .orElse(null);
        try {
            if (coolP == null){
                LyCalculateDto chillWaterFlow = lyCalculateDto
                        .stream()
                        .filter(dto -> dto.getParamName().equals("chillWaterFlow"))
                        .findFirst()
                        .orElse(null);
                LyCalculateDto chillWaterMainReturnTemp = lyCalculateDto
                        .stream()
                        .filter(dto -> dto.getParamName().equals("chillWaterMainReturnTemp"))
                        .findFirst()
                        .orElse(null);;
                LyCalculateDto chillWaterMainSupplyTemp = lyCalculateDto
                        .stream()
                        .filter(dto -> dto.getParamName().equals("chillWaterMainSupplyTemp"))
                        .findFirst()
                        .orElse(null);;
                //子系统提供冷机上一小时供冷量，直接取值
                //如果不存在进行运算  冷站瞬时总供冷量(KW)=冷冻水总管流量chillWaterFlow *（冷冻水回水总管温度chillWaterMainReturnTemp -冷冻水供水总管温度chillWaterMainSupplyTemp ）*4.2/3.6
                BigDecimal chillWaterFlowValue = new BigDecimal("0.00");
                BigDecimal chillWaterMainReturnTempValue = new BigDecimal("0.00");
                BigDecimal chillWaterMainSupplyTempValue = new BigDecimal("0.00");
                BigDecimal bd1 = new BigDecimal("4.2");
                BigDecimal bd2 = new BigDecimal("3.6");
                DeviceMessage deviceMessageChillWaterFlow = deviceEqIdParamMap.get(chillWaterFlow.getEqId() + "_" + chillWaterFlow.getParamName());
                if (deviceMessageChillWaterFlow != null){
                    chillWaterFlowValue = new BigDecimal(getRedisValue(deviceMessageChillWaterFlow)).setScale(2, BigDecimal.ROUND_HALF_UP);;
                }
                DeviceMessage deviceMessageChillWaterMainReturnTemp = deviceEqIdParamMap.get(chillWaterMainReturnTemp.getEqId() + "_" + chillWaterMainReturnTemp.getParamName());
                if (deviceMessageChillWaterMainReturnTemp != null){
                    chillWaterMainReturnTempValue = new BigDecimal(getRedisValue(deviceMessageChillWaterMainReturnTemp)).setScale(2, BigDecimal.ROUND_HALF_UP);;
                }
                DeviceMessage deviceMessageChillWaterMainSupplyTemp = deviceEqIdParamMap.get(chillWaterMainSupplyTemp.getEqId() + "_" + chillWaterMainSupplyTemp.getParamName());
                if (deviceMessageChillWaterMainSupplyTemp != null){
                    chillWaterMainSupplyTempValue = new BigDecimal(getRedisValue(deviceMessageChillWaterMainSupplyTemp)).setScale(2, BigDecimal.ROUND_HALF_UP);;
                }
                result = chillWaterMainReturnTempValue.subtract(chillWaterMainSupplyTempValue).abs();

                result = chillWaterFlowValue.multiply(result).multiply(bd1).divide(bd2,BigDecimal.ROUND_HALF_UP).abs();

                logger.info("【大商业】冷站瞬时总供冷量计算公式: 冷冻水总管流量chillWaterFlow{} *（冷冻水回水总管温度chillWaterMainReturnTemp{} -冷冻水供水总管温度chillWaterMainSupplyTemp{} ）*4.2/3.6",
                        chillWaterFlowValue, chillWaterMainReturnTempValue, chillWaterMainSupplyTempValue);
                logger.info("【大商业】冷站瞬时总供冷量计算结果：{}",result);

                List<DeviceMessage> deviceMessagesList = deviceParamListMap.get("LZJS_coolP");

                if (!CollectionUtils.isEmpty(deviceMessagesList)){
                    for (DeviceMessage deviceMessage : deviceMessagesList){
                        deviceMessage.setValue(result.toString());
                        deviceMessage.setUpdateTime(ConvertUtil.getNowDateTime("yyyyMMddHHmmss"));
                        sendMessage(deviceMessage);
                        logger.info("【大商业】【发送】冷站瞬时总供冷量数据: "+deviceMessage.getEqId()+"_"+deviceMessage.getParamId()+"值为："+result);
                    }
                }
            }else {
                DeviceMessage deviceMessageChillWaterFlow = deviceEqIdParamMap.get(coolP.getEqId() + "_" + coolP.getParamName());
                if (deviceMessageChillWaterFlow != null){
                    result = new BigDecimal(getRedisValue(deviceMessageChillWaterFlow)).setScale(2, BigDecimal.ROUND_HALF_UP);;
                }
                logger.info("【大商业】(子系统提供)冷站瞬时总供冷量数据: "+deviceMessageChillWaterFlow.getEqId()+"_"+deviceMessageChillWaterFlow.getParamId()+"值为："+result);
            }
            return result.toString();
        }catch (Exception e){
            logger.info("【大商业】冷站瞬时总供冷量数据获取失败,请检查计算公式或redis：{}", e.getMessage());
        }
        return result.toString();
    }


    /***
     * @program:
     * @description: 冷站上一小时累计能耗
     */
    private void energyConsumptionLastHour(List<LyCalculateDto> lyCalculateDto){
        List<LyCalculateDto> shangyixiaoshinenghaoList = lyCalculateDto
                .stream()
                .filter(dto -> dto.getParamName().equals("wD_shangyixiaoshinenghao"))
                .collect(Collectors.toList());
        //查出所有配置wD_shangyixiaoshinenghao的点位累计和就是累计耗电量
        BigDecimal result = new BigDecimal("0.00");
        try {
            if (!CollectionUtils.isEmpty(shangyixiaoshinenghaoList)){
                for (LyCalculateDto shangyixiaoshinenghao: shangyixiaoshinenghaoList) {
                    DeviceMessage deviceMessage = deviceEqIdParamMap.get(shangyixiaoshinenghao.getEqId() + "_" + shangyixiaoshinenghao.getParamName());
                    if (deviceMessage != null) {
                        BigDecimal bd = new BigDecimal(getRedisValue(deviceMessage)).setScale(2, BigDecimal.ROUND_HALF_UP);
                        result = result.add(bd);
                    }
                }
                List<DeviceMessage> deviceMessagesList = deviceParamListMap.get("LZJS_wD_lengyuanshangyixiaoshinenghao");
                if (!CollectionUtils.isEmpty(deviceMessagesList)){
                    for (DeviceMessage deviceMessage : deviceMessagesList){
                        deviceMessage.setValue(result.toString());
                        deviceMessage.setUpdateTime(ConvertUtil.getNowDateTime("yyyyMMddHHmmss"));
                        sendMessage(deviceMessage);
                        logger.info("【大商业】【发送】冷站上一小时累计能耗: "+deviceMessage.getEqId()+"_"+deviceMessage.getParamId()+"值为："+result);
                    }
                }
            }else {
                logger.info("【大商业】子系统已提供上一小时累计能耗,无需计算");
            }
        }catch (Exception e){
            logger.info("【大商业】上一小时累计能耗获取失败:{}", e.getMessage());
        }
    }

    /***
     * @program:
     * @description: 冷机组COP
     */
    private void coolerCOP(String coolingCapacityValue, List<LyCalculateDto> lyCalculateDto){
        List<LyCalculateDto> elecConsumPList = lyCalculateDto
                .stream()
                .filter(dto -> dto.getParamName().equals("elecConsumP")
                        &&(dto.getClassCode().equals("ACCCSC") || dto.getClassCode().equals("ACCCCC")))
                .collect(Collectors.toList());
        //查出所有配置elecConsumPList的点位累计和就是冷机准点有功功率
        BigDecimal result = new BigDecimal("0.00");
        for (LyCalculateDto elecConsumP : elecConsumPList) {
            DeviceMessage deviceMessage = deviceEqIdParamMap.get(elecConsumP.getEqId() + "_" + elecConsumP.getParamName());
            if (deviceMessage != null) {
                BigDecimal bd = new BigDecimal(getRedisValue(deviceMessage)).setScale(2, BigDecimal.ROUND_HALF_UP);
                result = result.add(bd);
            }
        }
        logger.info("【大商业】（计算后）冷机组准点有功功率的总和：{}", result);
        BigDecimal powerConsumption = new BigDecimal(coolingCapacityValue).setScale(2, BigDecimal.ROUND_HALF_UP);
        BigDecimal resultReturn = result.compareTo(BigDecimal.ZERO) == 0 ? result : powerConsumption.divide(result, BigDecimal.ROUND_HALF_UP);
        logger.info("【大商业】冷机组COP计算公式：冷站瞬时总供冷量{}÷冷机组准点有功功率的总和{}={}",powerConsumption, result, resultReturn);
        List<DeviceMessage> deviceMessagesList = deviceParamListMap.get("LZJS_cOP");
        if (!CollectionUtils.isEmpty(deviceMessagesList)) {
            for (DeviceMessage deviceMessage : deviceMessagesList) {
                deviceMessage.setValue(resultReturn.toString());
                deviceMessage.setUpdateTime(ConvertUtil.getNowDateTime("yyyyMMddHHmmss"));
                sendMessage(deviceMessage);
                logger.info("【大商业】【发送】冷机组COP: " + deviceMessage.getEqId() + "_" + deviceMessage.getParamId() + "值为：" + resultReturn);
            }
        }

    }
    /***
     * @program:
     * @description: 冷站COP
     */
    private void ColdStationCOP(String coolingCapacityValue, List<LyCalculateDto> lyCalculateDto){
        List<LyCalculateDto> elecConsumPList = lyCalculateDto
                .stream()
                .filter(dto -> dto.getParamName().equals("elecConsumP"))
                .collect(Collectors.toList());
        //查出所有配置elecConsumPList的点位累计和就是冷机准点有功功率
        BigDecimal result = new BigDecimal("0.00");
        for (LyCalculateDto elecConsumP : elecConsumPList) {
            DeviceMessage deviceMessage = deviceEqIdParamMap.get(elecConsumP.getEqId() + "_" + elecConsumP.getParamName());
            if (deviceMessage != null) {
                BigDecimal bd = new BigDecimal(getRedisValue(deviceMessage)).setScale(2, BigDecimal.ROUND_HALF_UP);
                logger.info("【大商业】{}的有功功率为：{}", elecConsumP.getName(), bd);
                result = result.add(bd);
            }
        }
        logger.info("【大商业】（计算后）冷站的准点有功功率的总和：{}",result);
        BigDecimal powerConsumption = new BigDecimal(coolingCapacityValue).setScale(2, BigDecimal.ROUND_HALF_UP);;
        BigDecimal resultReturn = result.compareTo(BigDecimal.ZERO) == 0? result :powerConsumption.divide(result,BigDecimal.ROUND_HALF_UP);
        logger.info("【大商业】冷站COP计算公式：冷站瞬时总供冷量{}÷冷站准点有功功率的总和{}={}",powerConsumption, result, resultReturn);
        List<DeviceMessage> deviceMessagesList = deviceParamListMap.get("LZJS_sysCOP");
        if (!CollectionUtils.isEmpty(deviceMessagesList)){
            for (DeviceMessage deviceMessage : deviceMessagesList){
                deviceMessage.setValue(resultReturn.toString());
                deviceMessage.setUpdateTime(ConvertUtil.getNowDateTime("yyyyMMddHHmmss"));
                sendMessage(deviceMessage);
                logger.info("【大商业】【发送】冷站COP"+deviceMessage.getEqId()+"_"+deviceMessage.getParamId()+"值为："+resultReturn);
            }
        }
    }

    public String getRedisValue(DeviceMessage deviceMessage){
        //data.Pj3505030030.BA.Eq3505030030fc99271e85ea40cb832e75ad3ebf5217-8009
        String key = "data.Pj" + gcId + "." + deviceMessage.getCollectCode() + "." + deviceMessage.getEqId()+ "-" +deviceMessage.getParamId();
        DeviceMessage device = JSON.parseObject(JSON.toJSONString(redisUtil.get(key)), DeviceMessage.class);
        return device.getValue();
    }


    @Override
    public void dispatchCommand(String meter, Integer funcid, String value, String message) {
    }

    @Override
    public boolean processData(String... obj) throws Exception {
        return false;
    }


}
