create table if not exists tree_node (
    tree_id bigint not null,
    id bigint not null,
    parent_id bigint null,
    left_child_id bigint null,
    right_child_id bigint null,
    value bigint not null,
    created_at datetime not null,
    updated_at datetime not null,
    primary key (tree_id, id),
    index idx_tree_node_parent (tree_id, parent_id)
);

create table if not exists tree_calc_task (
    task_id varchar(64) primary key,
    tree_id bigint not null,
    root_id bigint null,
    status varchar(32) not null,
    has_path boolean null,
    max_leaf_to_leaf_sum bigint null,
    processed_nodes bigint not null,
    error_code varchar(64) null,
    error_message varchar(512) null,
    created_at datetime not null,
    updated_at datetime not null
);

create table if not exists tree_calc_node_state (
    task_id varchar(64) not null,
    tree_id bigint not null,
    node_id bigint not null,
    parent_id bigint null,
    left_gain bigint null,
    right_gain bigint null,
    down_sum bigint null,
    remaining_children int not null,
    processed boolean not null,
    updated_at datetime not null,
    primary key (task_id, tree_id, node_id),
    index idx_ready_nodes (task_id, processed, remaining_children),
    index idx_parent (task_id, tree_id, parent_id)
);
