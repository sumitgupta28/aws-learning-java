package com.example.sharding.topology;

/** Whether writes follow one ring or are written to both migration rings. */
public enum ShardMode {
    NORMAL,
    DUAL_WRITE
}
