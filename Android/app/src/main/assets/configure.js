'use strict';
const fs = require('node:fs');
const [uin, portString, accessToken] = fs.readFileSync('/opt/tiezhu/login.key','utf8').split('\n');
const port = Number(portString);
if (!/^[1-9]\d{4,10}$/.test(uin) || !/^[a-f0-9]{64}$/.test(accessToken) ||
    !Number.isInteger(port) || port < 20000 || port > 48999) throw Error('Invalid settings');
function write(name, value) {
    fs.writeFileSync('data/'+name+'.tmp',JSON.stringify(value),{mode:0o600});
    fs.renameSync('data/'+name+'.tmp','data/'+name);
}
const allow = {get_login_info:{params:'none'},get_group_list:{params:'none'},
    get_group_msg_history:{},get_msg:{},set_msg_emoji_like:{}};
const service = {name:'TieZhu',host:'127.0.0.1',port,path:'/',accessToken,
    messageFormat:'array',reportSelfMessage:false,enableWebSocket:false,actionPolicy:{allow}};
write('account-binding.json',{uin,enrolledPid:null});
write('config/onebot_'+uin+'.json',{
    mode:'snapshot',networks:{httpServers:[service],httpClients:[],wsServers:[],wsClients:[]},
    statusCommand:{enabled:false,swallow:false,cooldownSeconds:5,trigger:'#状态'},notifications:{channelIds:[]}
});
write('config/runtime.json',{webuiHost:'127.0.0.1',webuiPort:port+1,logMaxTotalMb:2,logRetainDays:0,
    logPerUin:false,updateCheck:false});
