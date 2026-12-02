// SPDX-License-Identifier: MIT
pragma solidity 0.8.24;

import {Script} from "forge-std/Script.sol";
import {IERC20} from "@openzeppelin/contracts/token/ERC20/IERC20.sol";
import {MallPaymentRouter} from "../src/MallPaymentRouter.sol";

/**
 * forge script script/Deploy.s.sol --rpc-url $BSC_TESTNET_RPC --broadcast
 * Required env: USDT_ADDRESS, TREASURY_ADDRESS, FEE_BPS, RELEASE_DELAY_SECONDS, DEPLOYER_PRIVATE_KEY
 */
contract Deploy is Script {
    function run() external returns (MallPaymentRouter router) {
        address usdt = vm.envAddress("USDT_ADDRESS");
        address treasury = vm.envAddress("TREASURY_ADDRESS");
        uint16 feeBps = uint16(vm.envUint("FEE_BPS"));
        uint64 releaseDelay = uint64(vm.envUint("RELEASE_DELAY_SECONDS"));
        uint256 deployerKey = vm.envUint("DEPLOYER_PRIVATE_KEY");

        vm.startBroadcast(deployerKey);
        router = new MallPaymentRouter(IERC20(usdt), treasury, feeBps, releaseDelay);
        vm.stopBroadcast();
    }
}
